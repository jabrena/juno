package io.github.jabrena.juno.usecases.ai.dm.runner.service;

import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.net.http.Json;
import io.github.jabrena.juno.hardware.net.http.JsonValue;
import io.github.jabrena.juno.hardware.security.SecretStore;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.usecases.ai.dm.runner.model.DayPeriod;
import io.github.jabrena.juno.usecases.ai.dm.runner.model.RunnerModel;
import io.github.jabrena.juno.util.Delay;
import io.github.jabrena.juno.util.mvc.Task;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

/**
 * Finds the local time where the board is without holding up the frame loop: a virtual thread joins Wi-Fi with the
 * {@code wifi.ssid} and {@code wifi.password} from the board's secret store, geolocates the public IP with
 * <a href="https://ipinfo.io">ipinfo.io</a>, then asks <a href="https://open-meteo.com">Open-Meteo</a> for the current
 * time at those coordinates, in their own time zone. The thread only publishes its progress and result in
 * {@code volatile} fields; {@link #step()}, run by the router once a frame, copies them into the model, so the model is
 * only ever touched by the frame loop. Any missing secret or failed step ends the lookup with the time unknown, and the
 * game stays at night. Once the time is known, each step runs the model's clock forward.
 *
 * @since 0.3.0
 */
public final class LocalTimeService implements Task {
    private static final int UNKNOWN = -1;
    private static final int MAX_CONNECTION_SECONDS = 20;
    /** The first HTTPS request right after Wi-Fi connects can fail while DHCP and DNS settle. */
    private static final int NETWORK_SETTLE_MILLIS = 2000;
    private static final int HTTP_STATUS_OK = 200;
    /** {@code "2026-12-08T11:15"}: the hour starts after the {@code T}. */
    private static final int TIME_TEXT_LENGTH = 16;
    private static final int HOUR_OFFSET = 11;
    private static final int MINUTE_OFFSET = 14;

    private final Wifi wifi;
    private final SecretStore secrets;
    private final RunnerModel model;
    private final Clock clock;
    private final byte[] location = new byte[32];
    private final byte[] time = new byte[24];
    private final HttpClient client = HttpClient.newHttpClient();
    /** Written by the lookup thread, read by the frame loop. {@code finished} is written last. */
    private volatile String status = "Starting";
    private volatile int foundMinute = UNKNOWN;
    private volatile int foundAtMillis;
    private volatile boolean finished;
    private boolean started;
    private boolean applied;

    public LocalTimeService(Wifi wifi, SecretStore secrets, RunnerModel model, Clock clock) {
        this.wifi = wifi;
        this.secrets = secrets;
        this.model = model;
        this.clock = clock;
    }

    /** Starts the lookup thread on the first frame, then hands its progress and result to the model. */
    @Override
    public void step() {
        if (!started) {
            started = true;
            Thread.startVirtualThread(this::lookUp);
        }
        if (applied) {
            model.tick(clock.millis());
            return;
        }
        model.timeStatus(status);
        if (finished) {
            applied = true;
            if (foundMinute != UNKNOWN) {
                model.setLocalTime(foundMinute, foundAtMillis);
                model.tick(clock.millis());
            }
            model.finishTimeLookup();
            Serial.print("Palette: ");
            Serial.println(DayPeriod.name(model.period()));
        }
    }

    /** The lookup thread: every blocking call of the lookup happens here, never in a frame. */
    private void lookUp() {
        try {
            if (!connect()) {
                return;
            }
            status = "Wi-Fi connected";
            Delay.millis(NETWORK_SETTLE_MILLIS);
            status = "Locating this board";
            if (!locate()) {
                fail("no location");
                return;
            }
            status = "Reading the local time";
            int minute = localMinute();
            if (minute == UNKNOWN) {
                fail("no local time");
                return;
            }
            foundAtMillis = clock.millis();
            foundMinute = minute;
            status = "Local time found";
            finished = true;
        } catch (IOException | InterruptedException | RuntimeException e) {
            fail("lookup failed");
        }
    }

    private boolean connect() {
        String ssid = secrets.getString("wifi.ssid");
        String password = secrets.getString("wifi.password");
        if (ssid == null || password == null) {
            fail("no Wi-Fi secrets in the store");
            return false;
        }
        status = "Joining Wi-Fi";
        wifi.begin(ssid, password);
        int seconds = 0;
        while (wifi.status() != Wifi.STATUS_CONNECTED && seconds < MAX_CONNECTION_SECONDS) {
            Delay.millis(1000);
            seconds = seconds + 1;
        }
        if (wifi.status() != Wifi.STATUS_CONNECTED) {
            fail("Wi-Fi connection failed");
            return false;
        }
        Serial.println("Local time: Wi-Fi connected");
        return true;
    }

    private void fail(String reason) {
        Serial.print("Local time: ");
        Serial.println(reason);
        status = "Offline: night";
        finished = true;
    }

    /** Fills {@link #location} with the NUL-terminated {@code "lat,lon"} of the board's public IP. */
    private boolean locate() throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create("https://ipinfo.io/json")).build();
        HttpResponse<String> reply = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (reply.statusCode() != HTTP_STATUS_OK || reply.body().length() == 0) {
            Serial.print("Local time: ipinfo.io status ");
            Serial.println(reply.statusCode());
            return false;
        }
        JsonValue info = Json.parse(reply.body());
        JsonValue loc = info.get("loc");
        int length = loc.isString() ? loc.copyString(location, location.length - 1) : -1;
        if (length <= 0) {
            Serial.println("Local time: ipinfo.io sent no location");
            return false;
        }
        location[length] = 0;
        Serial.print("Public IP: ");
        Serial.println(info.get("ip").asString());
        Serial.print("Location: ");
        Serial.print(info.get("city").asString());
        Serial.print(" (");
        Serial.print(loc.asString());
        Serial.println(")");
        return true;
    }

    /** Reads Open-Meteo's {@code current.time}, which is local to the coordinates with {@code timezone=auto}. */
    private int localMinute() throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(timeUri())).build();
        HttpResponse<String> reply = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (reply.statusCode() != HTTP_STATUS_OK || reply.body().length() == 0) {
            Serial.print("Local time: Open-Meteo status ");
            Serial.println(reply.statusCode());
            return UNKNOWN;
        }
        JsonValue current = Json.parse(reply.body()).get("current");
        JsonValue text = current.get("time");
        int length = text.isString() ? text.copyString(time, time.length) : -1;
        if (length < TIME_TEXT_LENGTH || time[HOUR_OFFSET - 1] != 'T' || time[MINUTE_OFFSET - 1] != ':') {
            Serial.println("Local time: Open-Meteo sent no time");
            return UNKNOWN;
        }
        int hour = digits(HOUR_OFFSET);
        int minute = digits(MINUTE_OFFSET);
        if (hour < 0 || hour > 23 || minute < 0 || minute > 59) {
            Serial.println("Local time: Open-Meteo sent a bad time");
            return UNKNOWN;
        }
        Serial.print("Local time: ");
        Serial.println(text.asString());
        return hour * 60 + minute;
    }

    /** The two-digit number at {@code offset} in {@link #time}, or -1 when it is not one. */
    private int digits(int offset) {
        int tens = time[offset] - '0';
        int units = time[offset + 1] - '0';
        if (tens < 0 || tens > 9 || units < 0 || units > 9) {
            return -1;
        }
        return tens * 10 + units;
    }

    private String timeUri() {
        StringBuilder uri = new StringBuilder(128);
        uri.append("https://api.open-meteo.com/v1/forecast?latitude=");
        int i = 0;
        while (location[i] != 0 && location[i] != ',') {
            uri.append((char) location[i]);
            i = i + 1;
        }
        uri.append("&longitude=");
        if (location[i] == ',') {
            i = i + 1;
        }
        while (location[i] != 0) {
            uri.append((char) location[i]);
            i = i + 1;
        }
        uri.append("&current=is_day&timezone=auto");
        return uri.toString();
    }
}
