package io.github.jabrena.juno.hardware.net;

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Test-only stand-in for the board's {@link Wifi}. An access point comes up listening; a join succeeds or fails in the
 * order {@link #joinOutcomes} gives, and each attempt is recorded in {@link #joins} as {@code ssid|password}.
 */
final class FakeWifi implements Wifi {
    /** Each attempted join, as {@code ssid|password}, in order. */
    final List<String> joins = new CopyOnWriteArrayList<>();
    /** Whether each join attempt succeeds, consumed in order; an empty queue means the join fails. */
    final Deque<Boolean> joinOutcomes = new ArrayDeque<>();
    /** Runs while a join is under way, before its outcome is known. */
    Runnable duringJoin = () -> {
    };
    /** Whether the board already has a connection when its access point starts. */
    /** How many {@link #status} reads report idle before the real status is reported. */
    int warmupReads;
    String accessPointSsid;
    /** How many times {@link #endAP} was called. */
    int accessPointsEnded;
    int status;
    final int[] accessPointAddress = {192, 168, 4, 1};
    final int[] stationAddress = {192, 168, 1, 42};

    @Override
    public void begin(String ssid, String password) {
        joins.add(ssid + "|" + password);
        duringJoin.run();
        if (Boolean.TRUE.equals(joinOutcomes.poll())) {
            status = STATUS_CONNECTED;
        } else {
            status = 0;
        }
    }

    @Override
    public void beginAP(String ssid, String password) {
        accessPointSsid = ssid;
        status = STATUS_AP_LISTENING;
    }

    @Override
    public void endAP() {
        accessPointsEnded++;
        if (status == STATUS_AP_LISTENING) {
            status = 0;
        }
    }

    @Override
    public int status() {
        if (warmupReads > 0) {
            warmupReads--;
            return 0;
        }
        return status;
    }

    @Override
    public void localIP(int[] octets) {
        int[] address = status == STATUS_AP_LISTENING ? accessPointAddress : stationAddress;
        System.arraycopy(address, 0, octets, 0, address.length);
    }

    @Override
    public void gatewayIP(int[] octets) {
        octets[0] = 192;
        octets[1] = 168;
        octets[2] = 1;
        octets[3] = 1;
    }

    @Override
    public void macAddress(int[] octets) {
        for (int index = 0; index < octets.length; index++) {
            octets[index] = index;
        }
    }

    /** The networks a scan finds, in order; none by default. */
    final List<String> scannedNames = new ArrayList<>();
    /** The scanned networks that are not joinable, by name. */
    final List<String> unjoinable = new ArrayList<>();
    /** How many scans ran. */
    int scans;

    @Override
    public int scanNetworks() {
        scans++;
        return scannedNames.size();
    }

    @Override
    public int scannedSsid(int index, byte[] name) {
        if (index < 0 || index >= scannedNames.size()) {
            return 0;
        }
        byte[] bytes = scannedNames.get(index).getBytes(StandardCharsets.UTF_8);
        int length = Math.min(bytes.length, name.length);
        System.arraycopy(bytes, 0, name, 0, length);
        return length;
    }

    @Override
    public int scannedRssi(int index) {
        return 0;
    }

    @Override
    public int scannedChannel(int index) {
        return 0;
    }

    @Override
    public int scannedBand(int index) {
        return 0;
    }

    @Override
    public int scannedSecurity(int index) {
        return SECURITY_UNKNOWN;
    }

    @Override
    public boolean scannedJoinable(int index) {
        return index >= 0 && index < scannedNames.size() && !unjoinable.contains(scannedNames.get(index));
    }
}
