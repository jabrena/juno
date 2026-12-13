import java.io.BufferedInputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManagerFactory;

/**
 * HTTP/1.1 load client for the board HTTP benchmarks. ApacheBench sends HTTP/1.0; the board keeps those connections open
 * when ab -k asks with Connection: Keep-Alive, but ab cannot measure HTTPS against a private CA. This client keeps one
 * persistent connection per worker and reports how many connections it opened. Passing a CA certificate switches to HTTPS: the server
 * certificate must chain to it and match the host (IP addresses included), and each new connection costs a handshake.
 *
 * <p>Usage: java scripts/KeepAliveLoad.java host port path requests concurrency [keepalive|close] [ca.pem]
 */
public class KeepAliveLoad {
    public static void main(String[] a) throws Exception {
        String host = a[0];
        int port = Integer.parseInt(a[1]);
        String path = a[2];
        int total = Integer.parseInt(a[3]);
        int conc = Integer.parseInt(a[4]);
        boolean keepAlive = a.length < 6 || a[5].equals("keepalive");
        SSLSocketFactory tls = a.length < 7 ? null : trusting(a[6]);
        AtomicInteger next = new AtomicInteger();
        long[] lat = new long[total];
        AtomicInteger connects = new AtomicInteger();
        AtomicInteger errors = new AtomicInteger();
        AtomicInteger done = new AtomicInteger();
        byte[] request = ("GET " + path + " HTTP/1.1\r\nHost: " + host + "\r\n"
                + (keepAlive ? "" : "Connection: close\r\n") + "\r\n").getBytes(StandardCharsets.US_ASCII);
        Thread[] workers = new Thread[conc];
        long start = System.nanoTime();
        for (int w = 0; w < conc; w++) {
            workers[w] = Thread.ofPlatform().start(() -> {
                Socket socket = null;
                InputStream in = null;
                OutputStream out = null;
                int i;
                while ((i = next.getAndIncrement()) < total) {
                    long t0 = System.nanoTime();
                    try {
                        if (socket == null) {
                            socket = new Socket();
                            socket.setTcpNoDelay(true);
                            socket.setSoTimeout(10000);
                            socket.connect(new InetSocketAddress(host, port), 10000);
                            if (tls != null) {
                                SSLSocket secure = (SSLSocket) tls.createSocket(socket, host, port, true);
                                SSLParameters parameters = secure.getSSLParameters();
                                parameters.setEndpointIdentificationAlgorithm("HTTPS");
                                secure.setSSLParameters(parameters);
                                secure.startHandshake();
                                socket = secure;
                            }
                            in = new BufferedInputStream(socket.getInputStream());
                            out = socket.getOutputStream();
                            connects.incrementAndGet();
                        }
                        out.write(request);
                        out.flush();
                        boolean close = readResponse(in);
                        lat[i] = System.nanoTime() - t0;
                        done.incrementAndGet();
                        if (close || !keepAlive) {
                            socket.close();
                            socket = null;
                        }
                    } catch (IOException e) {
                        errors.incrementAndGet();
                        lat[i] = -1;
                        try { if (socket != null) socket.close(); } catch (IOException ignored) { }
                        socket = null;
                    }
                }
                try { if (socket != null) socket.close(); } catch (IOException ignored) { }
            });
        }
        for (Thread t : workers) t.join();
        double secs = (System.nanoTime() - start) / 1e9;
        long[] ok = Arrays.stream(lat).filter(v -> v > 0).sorted().toArray();
        double mean = Arrays.stream(ok).average().orElse(0) / 1e6;
        double p50 = ok.length == 0 ? 0 : ok[ok.length / 2] / 1e6;
        double p99 = ok.length == 0 ? 0 : ok[(int) Math.min(ok.length - 1, Math.ceil(ok.length * 0.99) - 1)] / 1e6;
        System.out.printf(Locale.ROOT, "rps=%.2f mean_ms=%.2f p50_ms=%.2f p99_ms=%.2f ok=%d errors=%d connects=%d%n",
                done.get() / secs, mean, p50, p99, done.get(), errors.get(), connects.get());
    }

    /** A TLS socket factory that trusts only the given PEM certificate. */
    static SSLSocketFactory trusting(String caPem) throws Exception {
        KeyStore trust = KeyStore.getInstance(KeyStore.getDefaultType());
        trust.load(null, null);
        try (InputStream input = new FileInputStream(caPem)) {
            trust.setCertificateEntry("ca", CertificateFactory.getInstance("X.509").generateCertificate(input));
        }
        TrustManagerFactory managers = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        managers.init(trust);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, managers.getTrustManagers(), null);
        return context.getSocketFactory();
    }

    /** Reads one response; returns true when the server asked to close the connection. */
    static boolean readResponse(InputStream in) throws IOException {
        int contentLength = -1;
        boolean close = false;
        String line = readLine(in);
        if (line == null || !line.startsWith("HTTP/1.")) throw new IOException("bad status: " + line);
        if (line.startsWith("HTTP/1.0")) close = true;
        while ((line = readLine(in)) != null && !line.isEmpty()) {
            String lower = line.toLowerCase();
            if (lower.startsWith("content-length:")) contentLength = Integer.parseInt(lower.substring(15).trim());
            else if (lower.startsWith("connection:")) close = lower.contains("close");
        }
        if (line == null) throw new IOException("eof in headers");
        if (contentLength < 0) throw new IOException("no content-length");
        int remaining = contentLength;
        byte[] buf = new byte[4096];
        while (remaining > 0) {
            int n = in.read(buf, 0, Math.min(buf.length, remaining));
            if (n < 0) throw new IOException("eof in body");
            remaining -= n;
        }
        return close;
    }

    static String readLine(InputStream in) throws IOException {
        StringBuilder sb = new StringBuilder();
        int c;
        while ((c = in.read()) >= 0) {
            if (c == '\n') {
                int len = sb.length();
                if (len > 0 && sb.charAt(len - 1) == '\r') sb.setLength(len - 1);
                return sb.toString();
            }
            sb.append((char) c);
        }
        return sb.length() == 0 ? null : sb.toString();
    }
}
