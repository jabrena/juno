---
title: "HTTP server"
description: "Serving HTTP and HTTPS requests from a Juno program with the JDK's com.sun.net.httpserver API: contexts, exchanges, request headers and bodies, streaming and HTTPS."
layout: page
---

A Juno program serves HTTP and HTTPS the way a JDK program does, with `com.sun.net.httpserver`: create an `HttpServer`
or `HttpsServer`, register a handler per path with `createContext`, and `start()` it. Juno has no other server API.
Connect to Wi-Fi first, since the server listens on the board's network address. The
[Board features](../../../features/board-features) page lists which boards serve plain HTTP and which serve HTTPS.

The board's server is a bounded subset of the JDK's: it serves a fixed number of connections at a time (two on the
ESP32 boards and the Portenta H7, and for HTTPS on the Pico 2 W; one on the UNO R4 WiFi and for plain HTTP on the
Pico 2 W), on virtual threads that `start()` launches, so the program's own `main` keeps running.

## The API

| Class | Methods | Notes |
|---|---|---|
| `HttpServer` | `create(InetSocketAddress, int)`, `createContext(String, HttpHandler)`, `start()`, `stop(int)` | The backlog is ignored. A context matches by path prefix; the longest prefix wins. |
| `HttpsServer` | the same, plus `setHttpsConfigurator(HttpsConfigurator)` | Needs a configurator before `start()`. |
| `HttpsConfigurator` | `HttpsConfigurator(SSLContext)`, `getSSLContext()` | The context's key manager holds the server's certificate and key. |
| `HttpExchange` | `getRequestMethod()`, `getRequestURI()`, `getRequestHeaders()`, `getRequestBody()`, `getResponseHeaders()`, `sendResponseHeaders(int, long)`, `getResponseBody()` | One exchange per request; close the response body to end it. |
| `Headers` | `getFirst(String)` on request headers, `set(String, String)` on response headers | The response sends only `Content-Type`, with any value. |

Use `java.net.HttpURLConnection`'s constants, such as `HTTP_OK` and `HTTP_NOT_FOUND`, for the status codes:
`javac` copies them into the program, so they cost nothing on the board.

## Creating REST APIs

Register one handler per route, then `start()` the server. Each handler sets the content type, sends the status and
length with `sendResponseHeaders`, writes the body and closes it:

```java
HttpServer server = HttpServer.create(new InetSocketAddress(80), 4);
server.createContext("/api/status", exchange -> send(exchange, HTTP_OK, "{\"led\":\"off\"}"));
server.createContext("/", exchange -> send(exchange, HTTP_NOT_FOUND, "{\"title\":\"not found\"}"));
server.start();

static void send(HttpExchange exchange, int status, String body) throws IOException {
    exchange.getResponseHeaders().set("Content-Type", "application/json");
    exchange.sendResponseHeaders(status, body.length());
    try (OutputStream output = exchange.getResponseBody()) {
        for (int index = 0; index < body.length(); index++) {
            output.write(body.charAt(index));
        }
    }
}
```

`sendResponseHeaders` sends the status line and headers at once. A length above zero becomes `Content-Length`, and
`-1` means no body. The body's bytes go to the client as they are written, so a response can be as large as the
program can produce.

## Stopping the server

`stop(delay)` closes the port, waits up to `delay` seconds for the responses being sent, and ends the server's threads.
As in the JDK, a stopped server cannot start again: create a new one, which can use the same port. A client's idle
connection can delay the new server's first answers by up to five seconds, until the old thread lets go of it.
`WifiProvisioner` serves its setup form this way, so port 80 is free once the board has joined a network.

## Request headers and bodies

`getRequestHeaders().getFirst(name)` reads one request header, matched case-insensitively with spaces around the
value trimmed, or returns `null` when the request has none. Only the first 384 bytes of the request's header lines
are kept, and a value is truncated to 128 bytes.

`getRequestBody()` is an `InputStream` over the request's body. Its first 512 bytes arrive with the request; reading
past them takes the rest from the client, waiting up to five seconds for it, so a body can be larger than any buffer the
board holds. Compare the declared `Content-Length` header with the size your handler accepts before reading. A server
that never calls these two methods spends no memory on them.

## Streaming

Pass a length of `0` to `sendResponseHeaders` for a body of unknown length, such as an MJPEG camera stream: the body
then ends when the connection closes. A write throws `IOException` once the client has gone, which ends the stream:

```java
exchange.getResponseHeaders().set("Content-Type", "multipart/x-mixed-replace; boundary=frame");
exchange.sendResponseHeaders(HTTP_OK, 0);
try (OutputStream output = exchange.getResponseBody()) {
    while (true) {
        int length = camera.capture(frame);
        // write one part: its headers, then frame[0..length)
    }
} catch (IOException closed) {
    // the viewer disconnected
}
```

## Connections and keep-alive

The server keeps a connection open after a response with a known length, so the client's next request skips the TCP
connect and, for HTTPS, the TLS handshake:

- an HTTP/1.1 client's connection stays open unless it sends `Connection: close`;
- an HTTP/1.0 client's connection stays open only when it sends `Connection: Keep-Alive`, which ApacheBench's `ab -k`
  does;
- a response sent with length `0` (unknown length, as in [Streaming](#streaming)) always closes the connection, since
  its end is the end of the body.

A kept-open response carries `Connection: Keep-Alive` and `Keep-Alive: timeout=N`, the seconds the board waits for
the connection's next request. Every idle connection holds one of the server's few connections, so the board limits
how long it waits:

| Wait | Limit |
|---|---|
| A new connection's first request | 1 s; 3 s after the TLS handshake on the ESP32 boards and the Portenta H7 |
| The next request on a kept-open connection, ESP32 boards and Pico 2 W | 5 s, cut short as soon as another client is waiting: the idle connection is closed and the waiting client is served |
| The next request on a kept-open connection, UNO R4 WiFi and Portenta H7 | 1 s, since their Wi-Fi libraries cannot tell when another client is waiting |
| The rest of a request once it has started | 5 s |

A browser keeps several idle connections to a site, so a web page served from the board, such as
`ConnectFourWebGame`, stays responsive: a new connection never waits behind an idle one for long. A client must expect a
kept-open connection to be closed between requests, as HTTP allows, and resend on a new one.

To measure keep-alive, `ab -k` works for plain HTTP. `scripts/KeepAliveLoad.java` sends HTTP/1.1, keeps one connection
per worker, reports how many connections it opened, and also measures HTTPS when given the CA certificate that signed
the board's certificate:

```bash
java scripts/KeepAliveLoad.java <address> 80 /status 500 2 keepalive
java scripts/KeepAliveLoad.java <address> 443 /status 500 2 keepalive ca.crt
```

## HTTPS

`HttpsServer` serves HTTPS with a certificate and its private key, loaded the JDK way: a `CertificateFactory` reads the
certificate, a `KeyFactory("EC")` turns the key into a `PrivateKey`, and an in-memory `KeyStore` and `KeyManagerFactory`
hand both to an `SSLContext`. The key may be SEC1 (`BEGIN EC PRIVATE KEY`) or PKCS#8 (`BEGIN PRIVATE KEY`): the board's
TLS stack reads both. Use it on the boards whose TLS server support is listed on the
[Board features](../../../features/board-features) page; the UNO R4 WiFi has none.

### Creating the certificate

Create the pair on your computer with `openssl`. This makes an EC P-256 key and a certificate valid for ten years, for
the address clients will connect to:

```bash
openssl req -x509 -newkey ec -pkeyopt ec_paramgen_curve:prime256v1 -nodes -days 3650 \
  -subj /CN=<cert-ip> -addext subjectAltName=IP:<cert-ip>,DNS:<cert-ip> -keyout server.key -out server.crt
```

Keep both entries. Clients built on mbedTLS 2.x, such as the Nano ESP32 and the UNO R4 WiFi, match the address only
against the `DNS:` entry, while newer TLS stacks match the `IP:` one.

`server.key` is the private key. Keep it private: anyone who has it can impersonate the server. `server.crt` is the
public certificate that clients trust. A certificate signed by your own CA works the same way.

### Putting the certificate on the SD card

Copy both files, unchanged, to the root of the microSD card next to `application.properties`:

```text
microSD card/
├── application.properties   wifi.ssid and wifi.password
├── server.crt
└── server.key
```

The program reads both files at startup and builds its `SSLContext`; the server parses the identity in `start()` and
wipes the key, so the program does not hold it afterwards. On the Portenta H7 the
[`Mailbox`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/usecases/mailbox/server/Mailbox.java)
server reads them from the root of the Hat Carrier's microSD card.

### Building the certificate into the program

Without an SD card, let the Maven plugin put both files into the program:

```bash
./mvnw compile juno:flash -Djuno.main=<class> -Djuno.board=<board> \
  -Djuno.tls.certificate=server.crt -Djuno.tls.privateKey=server.key
```

The program opens them with `getResourceAsStream("/juno/tls/server.crt")` and `"/juno/tls/server.key"`. Whoever can read
the board's flash can read the key, so make a pair for that board alone, and keep the generated sketch private too.

### Testing the server

Find the board's address on the serial monitor, then call it from a computer that trusts the certificate. Pass
`--cacert` the CA's certificate when a CA signed `server.crt`:

```bash
curl --cacert server.crt https://<cert-ip>/api/status
```

When DHCP gives the board another address than the certificate names, keep the check by sending the certificate's
address to the board's: `--connect-to <cert-ip>:443:<address>:443`.

## Memory

The server's dispatch thread needs a larger carrier stack than the UNO R4 WiFi's default, so build a server for the R4
with `-Djuno.Xss=5120 -Djuno.Xmx=4096`. Check the build's `Arena:` line and `JUNO-RISK-002` before flashing.

## Examples

- [`NanoHttpServerSD`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/http/NanoHttpServerSD.java)
  and [`NanoHttpsServerSD`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/http/NanoHttpsServerSD.java)
  serve `GET /api/status` and `POST /api/led?state=on|off` over HTTP and HTTPS on the Nano ESP32, with the Wi-Fi
  credentials and the certificate on the SD card. The Cardputer, ESP32-CAM, UNO R4 WiFi and Portenta H7 have the same
  pair or its HTTP half.
- [`QHttpsServer`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/http/QHttpsServer.java)
  serves `GET /status` over HTTPS on the UNO Q, with the certificate built into the program.
- [`HttpServerHeader`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/http/HttpServerHeader.java)
  greets the caller by a request header.
- [`HttpServerBacklight`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/http/HttpServerBacklight.java)
  handles `POST` with an LCD Keypad Shield attached.
- [`AiThinkerEsp32CamStream`](https://github.com/jabrena/juno/blob/main/juno-examples/src/main/java/io/github/jabrena/juno/api/hardware/net/http/AiThinkerEsp32CamStream.java)
  streams the camera as MJPEG.
