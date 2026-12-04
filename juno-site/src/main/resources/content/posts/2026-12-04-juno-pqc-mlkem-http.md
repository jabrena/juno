---
title: "Post-quantum cryptography on the Arduino UNO R4 WiFi: from TLS to ML-KEM over HTTP"
description: "How Juno's earlier HTTPS support relates to TLS 1.3, what the new UNO R4 ML-KEM support provides, and how to exercise it with HttpServer and HttpClient."
date: 2026-12-04
layout: post
link: /blog/2026-12-04-juno-pqc-mlkem-http/
tags: [security, pqc, tls, http]
blogVisible: true
---

Post-quantum cryptography (PQC) is no longer a research topic; it has a deadline. NIST published the first
post-quantum standards in August 2024, including ML-KEM (FIPS 203) for key exchange, and plans to phase out RSA and
elliptic-curve cryptography between 2030 and 2035. Estimates of the quantum computer needed to break RSA-2048 keep
falling, too.

The risk is "harvest now, decrypt later": traffic recorded today can be decrypted once such a computer exists. That is
why the mainstream stack is already moving. Browsers and Cloudflare use hybrid ML-KEM key exchange in TLS 1.3 by
default, and JDK 24 added ML-KEM and ML-DSA to Java.

Microcontrollers are where this gets hard. An ML-KEM-512 public key is 800 bytes, against 32 bytes for a classical
X25519 key, and the UNO R4 WiFi has only 32 KB of RAM. On top of that, TLS on this board runs in the ESP32-S3 Wi-Fi
coprocessor, out of reach of the Java program. So a board can complete an HTTPS request, even over TLS 1.3, and still
have no post-quantum protection.

Juno's latest Arduino UNO R4 WiFi work takes the first step those limits allow: an experimental ML-KEM-512 API that
uses the board's hardware random number generator. Two boards can agree on a shared secret, for example over HTTP, but
this is not yet post-quantum TLS.

## Juno's security architecture for HTTPS

A Juno program secures network traffic with the same JDK classes it would use on a server: `HttpClient` for outgoing
requests and `HttpsServer` for incoming ones, both configured through an `SSLContext`. Juno does not implement TLS in
Java. The compiler links those classes to the board's native TLS stack, so the Java code stays the same across boards
while the protocol versions and algorithms come from the board.

```text
            outgoing HTTPS                                  incoming HTTPS
 Java    HttpClient + SSLContext (trust)               HttpsServer + SSLContext (identity)
           |                                              |
 Juno    compiler links to the native client           compiler links to the native server
           |                                              |
 Board   TLS client: roots, SNTP clock, SPKI pins      TLS server: certificate + private key
```

**Outgoing requests** (the board is the client). Security here is about trusting the server. The board checks the
server's certificate against its trusted root certificates, the hostname and the certificate's validity dates. Dates
need a correct clock, so Juno sets the time over SNTP before a verified request. A program can replace the roots with its
own CA through `SSLContext`, and can add SPKI pinning with `SpkiPinningTrustManager` on top of the normal checks.
There is no "trust all" option. Every Wi-Fi board supports outgoing HTTPS, including the UNO R4 WiFi.

**Incoming requests** (the board is the server). Security here is about proving the board's identity. The program
loads a certificate and its private key, typically from the microSD card, into an `SSLContext` and hands it to
`HttpsServer` through an `HttpsConfigurator`. Clients must trust that certificate. Only boards whose TLS stack can act
as a server support this, such as the Nano ESP32 and the Portenta H7. The UNO R4 WiFi cannot: its ESP32-S3
coprocessor offers TLS only to clients, and the RA4M1 has no room for a software TLS server. That is why the ML-KEM
server example below uses plain `HttpServer`.

In both directions, the key exchange is negotiated inside the board's TLS stack, out of reach of the Java program.
Post-quantum protection for HTTPS therefore has to come from the board's TLS stack, not from the application.

## Current TLS and PQC status

The TLS version a board negotiates is set by its native TLS stack, and Juno measures it on hardware with the
`JdkHttpsTls13` probe described below. PQC support is listed separately because it does not come from TLS: it is the
standalone ML-KEM-512 API.

| Board | Maximum TLS version | PQC support | TLS stack |
| --- | --- | --- | --- |
| Arduino UNO R4 WiFi | TLS 1.2 | ML-KEM-512, application level, since Juno 0.3 | ESP32-S3 coprocessor firmware |
| Arduino Nano ESP32 | TLS 1.2 | — | ESP32 TLS client |
| M5Stack Cardputer | TLS 1.2 | — | ESP32 TLS client |
| AI Thinker ESP32-CAM | TLS 1.2 | — | ESP32 TLS client |
| Raspberry Pi Pico 2 W | TLS 1.2 | — | Arduino-Pico secure client |
| Arduino Portenta H7 | TLS 1.2 | — | Mbed TLS |
| Arduino UNO R3 | — | — | none (no radio) |

No board negotiates post-quantum TLS yet. The PQC entry for the UNO R4 WiFi means a Java program can run ML-KEM-512
itself; its HTTPS connections still use classical key exchange.

## What TLS 1.3 means on the Arduino UNO R4 WiFi

The UNO R4 WiFi uses its ESP32-S3 Wi-Fi coprocessor for network operations. TLS 1.3 therefore depends on the
coprocessor firmware and the TLS capabilities exposed by that runtime; installing firmware is not, by itself, proof
that TLS 1.3 is available.

Juno's [`JdkHttpsTls13`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/http/JdkHttpsTls13.java)
probe checks both sides of the question:

1. It connects to an endpoint that accepts TLS 1.2 only.
2. It connects to an endpoint that accepts TLS 1.3 only.
3. It reports which handshakes succeeded after Wi-Fi, DNS, trusted roots and SNTP have been checked.

A successful TLS 1.3-only request proves that the board runtime negotiated TLS 1.3. A failed request is less
conclusive: it can also mean that the board clock, certificate roots, DNS or Wi-Fi connection is not ready. TLS 1.3
is a transport capability; it is not PQC support.

## The new UNO R4 PQC support

<img src="../../images/boards/arduino-uno-r4-wifi.png" alt="Arduino UNO R4 WiFi" width="280">

The first Juno PQC API is a fixed-buffer, allocation-free wrapper around ML-KEM-512:

| Value | Size |
|---|---:|
| Public key | 800 bytes |
| Private key | 1,632 bytes |
| Ciphertext | 768 bytes |
| Shared secret | 32 bytes |

The [`KEM`](https://github.com/jabrena/juno/blob/main/juno-api/src/main/java/io/github/jabrena/juno/javax/crypto/KEM.java)
API requires the application to provide every buffer. `generateKeyPair`, `encapsulate` and `decapsulate` return zero
on success and reject unsupported parameter sets or incorrectly sized buffers. The provider uses the RA4M1 SCE5
hardware entropy callback for randomized operations.

The UNO R4 integration has been exercised on hardware: ML-KEM-512 key generation, encapsulation and decapsulation
completed successfully. The native ML-DSA-44 provider also passed key generation, signing and verification, but
ML-DSA is not yet exposed as a Juno API. These results establish toolchain, entropy and memory-footprint
feasibility; they do not establish side-channel resistance, secure key storage or post-quantum TLS.

## Example: an ML-KEM HTTP server

The [`UnoR4MlKemHttpLoopback`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/security/UnoR4MlKemHttpLoopback.java)
example starts a plain `HttpServer` on the UNO R4 WiFi. It creates a key pair once at startup and exposes three
diagnostic endpoints:

- `GET /pqc/public-key` returns the 800-byte public key.
- `POST /pqc/exchange` accepts one 768-byte ML-KEM ciphertext.
- `GET /pqc/status` reports whether decapsulation completed.

The complete server source is shown below. The important part is that the native KEM operation is not performed inside
the HTTP handler. The handler validates the request length, sends the response and publishes a pending operation. The
main loop then performs decapsulation after the response has closed, keeping the small UNO R4 carrier stack out of the
native operation:

```java
package io.github.jabrena.juno.api.hardware.security;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.javax.crypto.KEM;
import io.github.jabrena.juno.javax.crypto.MlKemHttpExchange;
import io.github.jabrena.juno.util.Delay;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;

import static java.net.HttpURLConnection.HTTP_BAD_METHOD;
import static java.net.HttpURLConnection.HTTP_BAD_REQUEST;
import static java.net.HttpURLConnection.HTTP_OK;

@Board(ArduinoUnoR4WiFiBoard.class)
public final class UnoR4MlKemHttpLoopback {
    private static final int HTTP_PORT = 80;
    private static final int MAX_CONNECTION_ATTEMPTS = 30;
    private static final String CONTENT_TYPE = "Content-Type";
    private static final String JSON = "application/json";
    private static final Wifi WIFI = MCU.getWifi();
    private static byte[] serverPublicKey;
    private static byte[] serverPrivateKey;
    private static byte[] serverCiphertext;
    private static byte[] serverSharedSecret;
    private static volatile boolean exchangeComplete;
    private static volatile boolean sharedSecretMatches;
    private static volatile boolean decapsulationPending;

    private UnoR4MlKemHttpLoopback() {
    }

    public static void main(String[] args) throws Exception {
        Serial.begin(BaudRate.BAUD_115200);
        Serial.println("ML-KEM HTTP loopback starting");
        Delay.millis(2000);
        if (!connectWifi()) return;

        serverPublicKey = new byte[KEM.ML_KEM_512_PUBLIC_KEY_BYTES];
        serverPrivateKey = new byte[KEM.ML_KEM_512_PRIVATE_KEY_BYTES];
        serverCiphertext = new byte[MlKemHttpExchange.CIPHERTEXT_BYTES];
        serverSharedSecret = new byte[KEM.SHARED_SECRET_BYTES];
        int keyPair = KEM.generateKeyPair(KEM.ML_KEM_512, serverPublicKey, serverPrivateKey);
        Serial.print("ML-KEM-512 keypair: ");
        Serial.println(keyPair);

        HttpServer server = HttpServer.create(new InetSocketAddress(HTTP_PORT), 2);
        server.createContext("/pqc/status", UnoR4MlKemHttpLoopback::status);
        server.createContext("/pqc/public-key", UnoR4MlKemHttpLoopback::publicKey);
        server.createContext("/pqc/exchange", UnoR4MlKemHttpLoopback::exchange);
        server.start();
        printLocalIp();
        Serial.println("PQC HTTP loopback listening on port 80");

        int statusTicks = 0;
        while (true) {
            processPendingExchange();
            Delay.millis(100);
            statusTicks = statusTicks + 1;
            if (statusTicks < 50) continue;
            statusTicks = 0;
            Serial.print("PQC HTTP status exchange=");
            Serial.print(exchangeComplete);
            Serial.print(" arenaUsedBytes=");
            Serial.println(MCU.getBoardMemory().arenaUsedBytes());
        }
    }

    private static void exchange(HttpExchange exchange) throws IOException {
        if (!exchange.getRequestMethod().equals("POST")) {
            send(exchange, HTTP_BAD_METHOD, "{\"error\":\"method not allowed\"}");
            return;
        }
        int length = readCiphertext(exchange.getRequestBody());
        if (!MlKemHttpExchange.hasCiphertextLength(length)) {
            send(exchange, HTTP_BAD_REQUEST, "{\"error\":\"invalid ciphertext length\"}");
            return;
        }
        send(exchange, 202, "{\"kem\":\"accepted\"}");
        decapsulationPending = true;
    }

    private static void processPendingExchange() {
        if (!decapsulationPending) return;
        decapsulationPending = false;
        int decapsulation = MlKemHttpExchange.decapsulate(serverSharedSecret, serverCiphertext, serverPrivateKey);
        sharedSecretMatches = decapsulation == MlKemHttpExchange.SUCCESS;
        exchangeComplete = sharedSecretMatches;
    }

    private static int readCiphertext(InputStream input) throws IOException {
        int offset = 0;
        while (offset < serverCiphertext.length) {
            int read = input.read(serverCiphertext, offset, serverCiphertext.length - offset);
            if (read < 0) return offset;
            offset += read;
        }
        return offset;
    }

    private static void status(HttpExchange exchange) throws IOException {
        if (!exchange.getRequestMethod().equals("GET")) {
            send(exchange, HTTP_BAD_METHOD, "{\"error\":\"method not allowed\"}");
            return;
        }
        send(exchange, HTTP_OK, exchangeComplete
                ? "{\"exchange\":\"complete\",\"pqcTls\":false}"
                : "{\"exchange\":\"pending\",\"pqcTls\":false}");
    }

    private static void publicKey(HttpExchange exchange) throws IOException {
        if (!exchange.getRequestMethod().equals("GET")) {
            send(exchange, HTTP_BAD_METHOD, "{\"error\":\"method not allowed\"}");
            return;
        }
        exchange.getResponseHeaders().set(CONTENT_TYPE, "application/octet-stream");
        exchange.sendResponseHeaders(HTTP_OK, serverPublicKey.length);
        try (OutputStream output = exchange.getResponseBody()) {
            for (byte value : serverPublicKey) output.write(value & 0xff);
        }
    }

    private static void send(HttpExchange exchange, int status, String body) throws IOException {
        exchange.getResponseHeaders().set(CONTENT_TYPE, JSON);
        exchange.sendResponseHeaders(status, body.length());
        try (OutputStream output = exchange.getResponseBody()) {
            for (int index = 0; index < body.length(); index++) output.write(body.charAt(index));
        }
    }

    private static boolean connectWifi() {
        WIFI.begin(MCU.getSecretStore().getString("wifi.ssid"), MCU.getSecretStore().getString("wifi.password"));
        int attempts = 0;
        while (WIFI.status() != Wifi.STATUS_CONNECTED && attempts < MAX_CONNECTION_ATTEMPTS) {
            Delay.millis(1000);
            attempts = attempts + 1;
        }
        Serial.print(WIFI.status() == Wifi.STATUS_CONNECTED ? "WiFi connected status=" : "WiFi connection failed status=");
        Serial.println(WIFI.status());
        return WIFI.status() == Wifi.STATUS_CONNECTED;
    }

    private static void printLocalIp() {
        int[] ip = new int[4];
        WIFI.localIP(ip);
        Serial.print("IP: ");
        Serial.print(ip[0]);
        Serial.print('.');
        Serial.print(ip[1]);
        Serial.print('.');
        Serial.print(ip[2]);
        Serial.print('.');
        Serial.println(ip[3]);
    }
}
```

The complete example also connects to Wi-Fi through `SecretStore`, publishes JSON status, and compares the resulting
secret with the encapsulator's secret. It deliberately uses plain HTTP only on a trusted local network. The public key
endpoint is not authenticated, and the shared secret is not yet turned into an application encryption key.

Once the serial monitor prints the board's address, the endpoints can be exercised from the development machine with
`curl`. Replace `192.168.1.50` with the address after `IP:`:

```bash
# Download the 800-byte ML-KEM-512 public key
curl -s -o pqc-public-key.bin http://192.168.1.50/pqc/public-key
wc -c < pqc-public-key.bin
# 800

# Ask whether a ciphertext has been decapsulated
curl -s http://192.168.1.50/pqc/status
# {"exchange":"pending","pqcTls":false}

# A body that is not exactly 768 bytes is rejected
curl -s -X POST -H "Content-Type: application/octet-stream" \
  --data-binary "not a ciphertext" http://192.168.1.50/pqc/exchange
# {"error":"invalid ciphertext length"}

# Any method other than the expected one is rejected
curl -s -X DELETE http://192.168.1.50/pqc/status
# {"error":"method not allowed"}
```

A valid 768-byte ciphertext comes from the encapsulator below. Posting 768 random bytes is also accepted with `202`:
ML-KEM uses implicit rejection, so decapsulation of a forged ciphertext still succeeds and returns an unrelated
secret. A `complete` status therefore proves only that decapsulation ran, not that both sides agree on the secret.

## Example: an HttpClient encapsulator

The client needs the server's public key before it can encapsulate. The complete board-side example below reads the
800-byte key from `pqc-public-key.bin` on a Data Logger Shield microSD card. Copy the public key to that file during
provisioning. Keeping the key outside the source also avoids pretending that a public key downloaded over unauthenticated
HTTP is trusted. A development-machine client can download the binary key with a full JDK response handler; the
constrained Juno `ofByteArray()` handler is intended for smaller response buffers.

To create the key file, start the server, download its public key on the development machine, check its size and
copy it to the root of a FAT-formatted microSD card. On macOS, with the card mounted as `/Volumes/JUNO`:

```bash
curl -s -f -o pqc-public-key.bin http://192.168.1.50/pqc/public-key
test "$(wc -c < pqc-public-key.bin)" -eq 800 && echo "key OK"
shasum -a 256 pqc-public-key.bin
cp pqc-public-key.bin /Volumes/JUNO/pqc-public-key.bin
diskutil eject /Volumes/JUNO
```

Use the card's own mount point (`/media/$USER/<card>` on Linux). The file name must be exactly `pqc-public-key.bin`,
and the file must contain the raw 800 bytes with nothing appended. Record the SHA-256 fingerprint: comparing it with a
fingerprint obtained from the server over a trusted path is the only check in this diagnostic setup that the key was not
replaced in transit. The server generates a new key pair every time it starts, so create the file again after
resetting or reflashing the server.

Once the public key is available, the exchange uses the ordinary JDK-shaped `HttpClient` API:

```java
package io.github.jabrena.juno.api.hardware.security;

import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.device.sd.DataLoggerShield;
import io.github.jabrena.juno.hardware.device.sd.SdCard;
import io.github.jabrena.juno.hardware.net.Wifi;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.javax.crypto.KEM;
import io.github.jabrena.juno.javax.crypto.MlKemHttpExchange;
import io.github.jabrena.juno.jdk.net.URI;
import io.github.jabrena.juno.jdk.net.http.HttpClient;
import io.github.jabrena.juno.jdk.net.http.HttpRequest;
import io.github.jabrena.juno.jdk.net.http.HttpResponse;
import io.github.jabrena.juno.util.Delay;

import java.io.IOException;
import java.io.InputStream;

@Board(ArduinoUnoR4WiFiBoard.class)
public final class UnoR4MlKemHttpClient {
    private static final int MAX_CONNECTION_ATTEMPTS = 30;
    private static final String PUBLIC_KEY_FILE = "pqc-public-key.bin";
    private static final URI EXCHANGE_URI = URI.create("http://192.168.1.50/pqc/exchange");
    private static final URI STATUS_URI = URI.create("http://192.168.1.50/pqc/status");
    private static final Wifi WIFI = MCU.getWifi();
    private static final SdCard SD_CARD = new DataLoggerShield().getSdCard();

    private UnoR4MlKemHttpClient() {
    }

    public static void main(String[] args) throws Exception {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        if (!SD_CARD.begin()) {
            Serial.println("PQC client: microSD initialization failed");
            return;
        }
        if (!connectWifi()) return;

        byte[] serverPublicKey = new byte[KEM.ML_KEM_512_PUBLIC_KEY_BYTES];
        if (!loadPublicKey(serverPublicKey)) return;
        byte[] ciphertext = new byte[MlKemHttpExchange.CIPHERTEXT_BYTES];
        byte[] clientSecret = new byte[KEM.SHARED_SECRET_BYTES];
        int encapsulation = MlKemHttpExchange.encapsulate(ciphertext, clientSecret, serverPublicKey);
        Serial.print("ML-KEM-512 encapsulation: ");
        Serial.println(encapsulation);
        if (encapsulation != MlKemHttpExchange.SUCCESS) return;

        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpRequest exchange = HttpRequest.newBuilder(EXCHANGE_URI)
                    .header("Content-Type", "application/octet-stream")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(ciphertext))
                    .build();
            HttpResponse<String> response = client.send(exchange, HttpResponse.BodyHandlers.ofString());
            Serial.print("HTTP exchange status: ");
            Serial.println(response.statusCode());
            if (response.statusCode() != 202) return;

            HttpRequest status = HttpRequest.newBuilder(STATUS_URI).build();
            HttpResponse<String> result = client.send(status, HttpResponse.BodyHandlers.ofString());
            Serial.print("PQC status: ");
            Serial.println(result.body());
        }
    }

    private static boolean loadPublicKey(byte[] publicKey) throws IOException {
        try (InputStream input = SD_CARD.open(PUBLIC_KEY_FILE)) {
            if (input == null) {
                Serial.println("PQC client: public key file not found");
                return false;
            }
            int offset = 0;
            while (offset < publicKey.length) {
                int read = input.read(publicKey, offset, publicKey.length - offset);
                if (read < 0) {
                    Serial.println("PQC client: public key is truncated");
                    return false;
                }
                if (read > 0) offset += read;
            }
            if (input.read() >= 0) {
                Serial.println("PQC client: public key is too long");
                return false;
            }
            return true;
        }
    }

    private static boolean connectWifi() {
        WIFI.begin(MCU.getSecretStore().getString("wifi.ssid"), MCU.getSecretStore().getString("wifi.password"));
        int attempts = 0;
        while (WIFI.status() != Wifi.STATUS_CONNECTED && attempts < MAX_CONNECTION_ATTEMPTS) {
            Delay.millis(1000);
            attempts = attempts + 1;
        }
        Serial.println(WIFI.status() == Wifi.STATUS_CONNECTED ? "WiFi connected" : "WiFi connection failed");
        return WIFI.status() == Wifi.STATUS_CONNECTED;
    }
}
```

The server's `decapsulate` call should produce the same 32-byte value as `clientSecret`. In a real protocol, neither
side should use that raw value directly as an encryption key. The application must specify and review a KDF, AEAD,
transcript binding, authentication and replay policy. It must also use authenticated HTTPS or another authenticated
channel when obtaining the public key and sending the ciphertext.

## Compile, flash and run

The examples are built with the Juno Maven plugin from the repository root. Install the reactor once so
`juno-examples` resolves the current compiler and plugin:

```bash
./mvnw install -DskipTests
```

When a program reaches the `KEM` API, the plugin copies the reviewed ML-KEM provider sources from
`juno-third-parties/juno-pqc/native` into the generated sketch and compiles them with the ML-KEM-512 parameter set.
No extra flag is needed.

### 1. Store the Wi-Fi credentials

Both programs read `wifi.ssid` and `wifi.password` from the board's `SecretStore`. Find the board's serial port and
store each value once per board; the goal asks for it at a hidden prompt:

```bash
./mvnw -f juno-examples/pom.xml juno:boards
./mvnw -f juno-examples/pom.xml juno:secret \
  -Djuno.board=arduino-uno-r4-wifi \
  -Djuno.port=/dev/cu.usbmodem1101 \
  -Djuno.secret.key=wifi.ssid
./mvnw -f juno-examples/pom.xml juno:secret \
  -Djuno.board=arduino-uno-r4-wifi \
  -Djuno.port=/dev/cu.usbmodem1101 \
  -Djuno.secret.key=wifi.password
```

Replace `/dev/cu.usbmodem1101` with the port `juno:boards` reports. Always upload over USB serial.

### 2. Compile and flash the server

Check that the server compiles with the real Arduino toolchain without touching the board, then flash it and attach
the serial monitor:

```bash
./mvnw -f juno-examples/pom.xml compile juno:verify \
  -Djuno.main=io.github.jabrena.juno.api.hardware.security.UnoR4MlKemHttpLoopback \
  -Djuno.board=arduino-uno-r4-wifi
./mvnw -f juno-examples/pom.xml compile juno:flash \
  -Djuno.main=io.github.jabrena.juno.api.hardware.security.UnoR4MlKemHttpLoopback \
  -Djuno.board=arduino-uno-r4-wifi \
  -Djuno.port=/dev/cu.usbmodem1101
./mvnw -f juno-examples/pom.xml juno:monitor -Djuno.board=arduino-uno-r4-wifi
```

The monitor shows `ML-KEM-512 keypair: 0`, the board's address after `IP:`, and then a status line every five seconds
with `exchange=false` until a ciphertext arrives.

### 3. Copy the public key to the client's microSD card

With the server running, create `pqc-public-key.bin` and copy it to the client's microSD card with the commands shown
in the encapsulator example above. Repeat this step whenever the server restarts, because it then has a new key pair.

### 4. Compile and flash the client

Save the client listing as
`juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/security/UnoR4MlKemHttpClient.java`, replace
`192.168.1.50` in `EXCHANGE_URI` and `STATUS_URI` with the server's address, and fit the Data Logger Shield with the
microSD card to the second UNO R4 WiFi. Provision that board's Wi-Fi credentials as in step 1, then:

```bash
./mvnw -f juno-examples/pom.xml compile juno:verify \
  -Djuno.main=io.github.jabrena.juno.api.hardware.security.UnoR4MlKemHttpClient \
  -Djuno.board=arduino-uno-r4-wifi
./mvnw -f juno-examples/pom.xml compile juno:flash \
  -Djuno.main=io.github.jabrena.juno.api.hardware.security.UnoR4MlKemHttpClient \
  -Djuno.board=arduino-uno-r4-wifi \
  -Djuno.port=/dev/cu.usbmodem2101
./mvnw -f juno-examples/pom.xml juno:monitor -Djuno.board=arduino-uno-r4-wifi \
  -Djuno.port=/dev/cu.usbmodem2101
```

The client prints `ML-KEM-512 encapsulation: 0` and `HTTP exchange status: 202`. The server's monitor then reports
`exchange=true`, and `GET /pqc/status` returns `{"exchange":"complete","pqcTls":false}`:

```bash
curl http://192.168.1.50/pqc/status
```

## What this does—and does not—provide

This work provides a verified UNO R4 ML-KEM-512 primitive and a diagnostic application-layer exchange. It does not
replace TLS, add ML-KEM to the board's HTTPS handshake, authenticate the HTTP server, provide secure key storage or
make an application protocol secure without a reviewed KDF and AEAD design.

The useful mental model is therefore:

```text
ordinary HTTPS/TLS 1.3  ->  transport confidentiality and peer authentication
ML-KEM-512             ->  application-level key establishment
KDF + AEAD + identity   ->  application protocol protection still to be designed
```

Juno will treat future PQC TLS support as a separate board-runtime capability. A successful TLS 1.3 probe remains
valuable, but it is not evidence that the negotiated connection has post-quantum protection.
