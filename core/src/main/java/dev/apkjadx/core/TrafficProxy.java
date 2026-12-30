package dev.apkjadx.core;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.KeyStore;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.zip.GZIPInputStream;
import javax.net.ssl.*;

/**
 * Local HTTP/HTTPS intercepting proxy with packet-by-packet pause/edit/forward/drop
 * and ADB reverse-proxy helpers.
 */
public final class TrafficProxy implements Closeable {
    public record Decision(boolean forward, byte[] raw) {
        public static Decision drop() { return new Decision(false, null); }
        public static Decision forward(byte[] raw) { return new Decision(true, raw); }
    }

    public record Exchange(
            int id,
            String scheme,
            String method,
            String host,
            int port,
            String path,
            int status,
            int length,
            long durationMs,
            String requestText,
            String responseText) {}

    public interface Interceptor {
        CompletableFuture<Decision> pause(boolean isRequest, String summary, String rawText);
    }

    private static final String CA_PASS = "apkspyca";
    private final int port;
    private final ExecutorService pool = new ThreadPoolExecutor(
            4, 64, 60L, TimeUnit.SECONDS,
            new SynchronousQueue<>(),
            r -> {
                Thread t = new Thread(r, "apkspy-proxy");
                t.setDaemon(true);
                return t;
            },
            new ThreadPoolExecutor.CallerRunsPolicy());
    private static final int MAX_SSL_CACHE = 128;
    private final Map<String, SSLContext> sslCache = Collections.synchronizedMap(new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, SSLContext> eldest) {
            return size() > MAX_SSL_CACHE;
        }
    });
    private final AtomicInteger seq = new AtomicInteger(1);
    private volatile ServerSocket server;
    private volatile boolean running;
    private volatile boolean interceptRequests;
    private volatile boolean interceptResponses;
    private volatile Interceptor interceptor;
    private volatile Consumer<Exchange> historyListener;
    private volatile Consumer<String> errorListener;

    public TrafficProxy(int port) {
        this.port = port;
    }

    public int port() { return port; }
    public boolean isRunning() { return running; }
    public void setInterceptRequests(boolean on) { this.interceptRequests = on; }
    public void setInterceptResponses(boolean on) { this.interceptResponses = on; }
    public void setInterceptor(Interceptor i) { this.interceptor = i; }
    public void setHistoryListener(Consumer<Exchange> l) { this.historyListener = l; }
    public void setErrorListener(Consumer<String> l) { this.errorListener = l; }

    public static Path caDir() {
        return Path.of(System.getProperty("user.home"), ".apkstudio", "proxy-ca");
    }

    public static Path caCertFile() {
        return caDir().resolve("apkspy-ca.cer");
    }

    public static synchronized Path ensureCa() throws Exception {
        Path dir = Files.createDirectories(caDir());
        Path caP12 = dir.resolve("ca.p12");
        Path caCer = caCertFile();
        if (Files.isRegularFile(caP12) && Files.isRegularFile(caCer)) return caCer;
        String kt = ApktoolFacade.BIN.resolve("keytool").toString();
        runKeytool(kt, "-genkeypair", "-alias", "ca", "-keyalg", "RSA", "-keysize", "2048",
                "-validity", "3650", "-keystore", caP12.toString(), "-storetype", "PKCS12",
                "-storepass", CA_PASS, "-keypass", CA_PASS,
                "-dname", "CN=ApkSpy Proxy CA, O=ApkSpy", "-ext", "bc:c=ca:true");
        runKeytool(kt, "-exportcert", "-alias", "ca", "-keystore", caP12.toString(),
                "-storepass", CA_PASS, "-file", caCer.toString());
        return caCer;
    }

    static String validateHost(String host) {
        if (host == null || host.isBlank() || host.length() > 253 || !host.matches("[A-Za-z0-9._:-]+")) {
            throw new IllegalArgumentException("Invalid proxy target host: " + host);
        }
        return host;
    }

    private SSLContext sslContextForHost(String host) throws Exception {
        validateHost(host);
        SSLContext cached = sslCache.get(host);
        if (cached != null) return cached;
        synchronized (this) {
            cached = sslCache.get(host);
            if (cached != null) return cached;
            ensureCa();
            Path dir = caDir();
            Path caP12 = dir.resolve("ca.p12");
            Path caCer = caCertFile();
            Path tmp = Files.createTempDirectory(dir, "host-");
            try {
                String kt = ApktoolFacade.BIN.resolve("keytool").toString();
                Path hostP12 = tmp.resolve("host.p12");
                Path csr = tmp.resolve("host.csr");
                Path crt = tmp.resolve("host.crt");
                String san = host.matches("\\d+\\.\\d+\\.\\d+\\.\\d+") ? "SAN=ip:" + host : "SAN=dns:" + host;
                runKeytool(kt, "-genkeypair", "-alias", "host", "-keyalg", "RSA", "-keysize", "2048",
                        "-validity", "365", "-keystore", hostP12.toString(), "-storetype", "PKCS12",
                        "-storepass", CA_PASS, "-keypass", CA_PASS, "-dname", "CN=" + host);
                runKeytool(kt, "-certreq", "-alias", "host", "-keystore", hostP12.toString(),
                        "-storepass", CA_PASS, "-file", csr.toString());
                runKeytool(kt, "-gencert", "-alias", "ca", "-keystore", caP12.toString(),
                        "-storepass", CA_PASS, "-infile", csr.toString(), "-outfile", crt.toString(),
                        "-validity", "365", "-ext", san);
                runKeytool(kt, "-importcert", "-alias", "ca", "-keystore", hostP12.toString(),
                        "-storepass", CA_PASS, "-file", caCer.toString(), "-noprompt");
                runKeytool(kt, "-importcert", "-alias", "host", "-keystore", hostP12.toString(),
                        "-storepass", CA_PASS, "-file", crt.toString(), "-noprompt");

                KeyStore ks = KeyStore.getInstance("PKCS12");
                try (InputStream in = Files.newInputStream(hostP12)) {
                    ks.load(in, CA_PASS.toCharArray());
                }
                KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
                kmf.init(ks, CA_PASS.toCharArray());
                SSLContext ctx = SSLContext.getInstance("TLS");
                ctx.init(kmf.getKeyManagers(), null, null);
                sslCache.put(host, ctx);
                return ctx;
            } finally {
                try (var s = Files.walk(tmp)) {
                    s.sorted(Comparator.reverseOrder()).forEach(p -> {
                        try { Files.deleteIfExists(p); } catch (IOException ignored) {}
                    });
                }
            }
        }
    }

    private static void runKeytool(String... args) throws IOException, InterruptedException {
        Process p = new ProcessBuilder(args).redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes());
        if (!p.waitFor(30, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new IOException("keytool timed out after 30s: " + out);
        }
        if (p.exitValue() != 0) throw new IOException("keytool failed: " + out);
    }

    public void start() throws IOException {
        if (running) return;
        server = new ServerSocket(port);
        running = true;
        pool.execute(() -> {
            while (running) {
                try {
                    Socket client = server.accept();
                    pool.execute(() -> handleClient(client));
                } catch (IOException e) {
                    if (running && errorListener != null) errorListener.accept(e.getMessage());
                }
            }
        });
    }

    @Override
    public void close() {
        running = false;
        if (server != null) {
            try { server.close(); } catch (IOException ignored) {}
        }
        pool.shutdownNow();
    }

    private void handleClient(Socket client) {
        try (client) {
            client.setSoTimeout(30000);
            InputStream in = new BufferedInputStream(client.getInputStream());
            OutputStream out = client.getOutputStream();
            HttpMsg first = readHttpMessage(in, true);
            if (first == null) return;

            if ("CONNECT".equalsIgnoreCase(first.method)) {
                String[] hp = first.target.split(":");
                String host = hp[0];
                int targetPort = hp.length > 1 ? Integer.parseInt(hp[1]) : 443;
                out.write("HTTP/1.1 200 Connection Established\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                out.flush();

                SSLContext ctx = sslContextForHost(host);
                try (SSLSocket tlsClient = (SSLSocket) ctx.getSocketFactory().createSocket(client, host, targetPort, true)) {
                    tlsClient.setUseClientMode(false);
                    tlsClient.startHandshake();
                    InputStream tlsIn = new BufferedInputStream(tlsClient.getInputStream());
                    OutputStream tlsOut = tlsClient.getOutputStream();
                    HttpMsg req;
                    while ((req = readHttpMessage(tlsIn, true)) != null) {
                        boolean keepGoing = forwardExchange("https", host, targetPort, req, tlsOut, true);
                        if (!keepGoing) break;
                    }
                }
            } else {
                URI uri = URI.create(first.target);
                String host = uri.getHost() != null ? uri.getHost() : first.header("Host").split(":")[0];
                int targetPort = uri.getPort() > 0 ? uri.getPort() : 80;
                String path = (uri.getRawPath() == null || uri.getRawPath().isEmpty() ? "/" : uri.getRawPath())
                        + (uri.getRawQuery() != null ? "?" + uri.getRawQuery() : "");
                first.rewriteTarget(path);
                forwardExchange("http", host, targetPort, first, out, false);
            }
        } catch (Exception e) {
            if (running && errorListener != null) errorListener.accept(e.toString());
        }
    }

    private boolean forwardExchange(String scheme, String host, int targetPort, HttpMsg req,
                                    OutputStream clientOut, boolean tls) throws Exception {
        long start = System.currentTimeMillis();
        boolean clientKeepAlive = tls && !"close".equalsIgnoreCase(req.header("Connection"));
        byte[] reqRaw = req.toBytes();
        if (interceptRequests && interceptor != null) {
            Decision d = interceptor.pause(true, req.method + " " + host + req.target, decodeDisplay(reqRaw, null)).get();
            if (!d.forward()) {
                clientOut.write("HTTP/1.1 502 Dropped by ApkSpy\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                clientOut.flush();
                return false;
            }
            if (d.raw() != null) reqRaw = fixContentLength(d.raw(), clientKeepAlive);
        }

        byte[] respRaw;
        HttpMsg resp;
        try (Socket origin = tls
                ? SSLSocketFactory.getDefault().createSocket(host, targetPort)
                : new Socket(host, targetPort)) {
            origin.setSoTimeout(30000);
            OutputStream originOut = origin.getOutputStream();
            originOut.write(reqRaw);
            originOut.flush();
            InputStream originIn = new BufferedInputStream(origin.getInputStream());
            resp = readHttpMessage(originIn, false);
            if (resp == null) return false;
            respRaw = resp.toBytes(clientKeepAlive);
        }

        if (interceptResponses && interceptor != null) {
            Decision d = interceptor.pause(false, resp.status + " " + host + req.target, decodeDisplay(respRaw, resp.header("Content-Encoding"))).get();
            if (!d.forward()) {
                clientOut.write("HTTP/1.1 502 Dropped by ApkSpy\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                clientOut.flush();
                return false;
            }
            if (d.raw() != null) respRaw = fixContentLength(d.raw(), clientKeepAlive);
        }

        clientOut.write(respRaw);
        clientOut.flush();

        if (historyListener != null) {
            long ms = System.currentTimeMillis() - start;
            historyListener.accept(new Exchange(
                    seq.getAndIncrement(), scheme, req.method, host, targetPort, req.target,
                    resp.status, resp.body.length, ms,
                    decodeDisplay(reqRaw, req.header("Content-Encoding")),
                    decodeDisplay(respRaw, resp.header("Content-Encoding"))));
        }
        return clientKeepAlive;
    }

    private static byte[] fixContentLength(byte[] raw, boolean keepAlive) {
        String text = new String(raw, StandardCharsets.ISO_8859_1);
        int sep = text.indexOf("\r\n\r\n");
        int sepLen = 4;
        if (sep < 0) {
            sep = text.indexOf("\n\n");
            sepLen = 2;
        }
        if (sep < 0) return raw;
        String head = text.substring(0, sep).replace("\r\n", "\n");
        byte[] body = Arrays.copyOfRange(raw, sep + sepLen, raw.length);
        StringBuilder sb = new StringBuilder();
        boolean hasCl = false;
        String[] lines = head.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            String low = line.toLowerCase(Locale.ROOT);
            if (i > 0 && low.startsWith("content-length:")) {
                sb.append("Content-Length: ").append(body.length).append("\r\n");
                hasCl = true;
            } else if (i > 0 && (low.startsWith("content-encoding:") || low.startsWith("connection:"))) {
                continue;
            } else {
                sb.append(line).append("\r\n");
            }
        }
        if (!hasCl) sb.append("Content-Length: ").append(body.length).append("\r\n");
        sb.append("Connection: ").append(keepAlive ? "keep-alive" : "close").append("\r\n\r\n");
        byte[] headBytes = sb.toString().getBytes(StandardCharsets.ISO_8859_1);
        byte[] merged = new byte[headBytes.length + body.length];
        System.arraycopy(headBytes, 0, merged, 0, headBytes.length);
        System.arraycopy(body, 0, merged, headBytes.length, body.length);
        return merged;
    }

    private static String decodeDisplay(byte[] raw, String encoding) {
        if (encoding != null && encoding.toLowerCase(Locale.ROOT).contains("gzip")) {
            int sep = indexOfHeaderEnd(raw);
            if (sep > 0) {
                try (var gz = new GZIPInputStream(new ByteArrayInputStream(raw, sep, raw.length - sep))) {
                    byte[] plain = gz.readAllBytes();
                    return new String(raw, 0, sep, StandardCharsets.UTF_8) + new String(plain, StandardCharsets.UTF_8);
                } catch (IOException ignored) {}
            }
        }
        return new String(raw, StandardCharsets.UTF_8);
    }

    private static int indexOfHeaderEnd(byte[] raw) {
        for (int i = 0; i < raw.length - 3; i++) {
            if (raw[i] == '\r' && raw[i + 1] == '\n' && raw[i + 2] == '\r' && raw[i + 3] == '\n') return i + 4;
        }
        return -1;
    }

    private static HttpMsg readHttpMessage(InputStream in, boolean isRequest) throws IOException {
        ByteArrayOutputStream headBuf = new ByteArrayOutputStream();
        int prev = -1, cur, lineEndCount = 0;
        String firstLine = null;
        List<String> headers = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        while ((cur = in.read()) != -1) {
            headBuf.write(cur);
            if (cur == '\n') {
                String l = line.toString().replace("\r", "");
                line.setLength(0);
                if (firstLine == null) {
                    if (l.isEmpty()) continue;
                    firstLine = l;
                } else if (l.isEmpty()) {
                    break;
                } else {
                    headers.add(l);
                }
            } else {
                line.append((char) cur);
            }
        }
        if (firstLine == null) return null;

        HttpMsg msg = new HttpMsg(isRequest, firstLine, headers);
        String te = msg.header("Transfer-Encoding");
        String cl = msg.header("Content-Length");
        byte[] body;
        if (te != null && te.toLowerCase(Locale.ROOT).contains("chunked")) {
            body = readChunked(in);
        } else if (!cl.isEmpty()) {
            int len = Integer.parseInt(cl.trim());
            body = in.readNBytes(len);
        } else if (!isRequest && msg.status != 204 && msg.status != 304) {
            body = in.readAllBytes();
        } else {
            body = new byte[0];
        }
        msg.body = body;
        return msg;
    }

    private static byte[] readChunked(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        while (true) {
            String sizeLine = readAsciiLine(in);
            if (sizeLine == null) break;
            int semi = sizeLine.indexOf(';');
            if (semi >= 0) sizeLine = sizeLine.substring(0, semi);
            int size = Integer.parseInt(sizeLine.trim(), 16);
            if (size == 0) {
                while (true) {
                    String trailer = readAsciiLine(in);
                    if (trailer == null || trailer.isEmpty()) break;
                }
                break;
            }
            out.write(in.readNBytes(size));
            readAsciiLine(in); // CRLF after chunk
        }
        return out.toByteArray();
    }

    private static String readAsciiLine(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) != -1) {
            if (b == '\n') break;
            if (b != '\r') buf.write(b);
        }
        return (b == -1 && buf.size() == 0) ? null : buf.toString(StandardCharsets.US_ASCII);
    }

    private static final class HttpMsg {
        String firstLine;
        String method = "";
        String target = "";
        int status;
        final List<String> headers;
        byte[] body = new byte[0];

        HttpMsg(boolean isRequest, String firstLine, List<String> headers) {
            this.firstLine = firstLine;
            this.headers = new ArrayList<>(headers);
            String[] p = firstLine.split(" ", 3);
            if (isRequest && p.length >= 2) {
                method = p[0];
                target = p[1];
            } else if (!isRequest && p.length >= 2) {
                try { status = Integer.parseInt(p[1]); } catch (NumberFormatException ignored) {}
            }
        }

        void rewriteTarget(String newTarget) {
            this.target = newTarget;
            String[] p = firstLine.split(" ", 3);
            if (p.length >= 3) firstLine = p[0] + " " + newTarget + " " + p[2];
        }

        String header(String name) {
            String low = name.toLowerCase(Locale.ROOT) + ":";
            for (String h : headers) {
                if (h.toLowerCase(Locale.ROOT).startsWith(low)) return h.substring(low.length()).trim();
            }
            return "";
        }

        byte[] toBytes() {
            return toBytes(false);
        }

        byte[] toBytes(boolean keepAlive) {
            var sb = new StringBuilder();
            sb.append(firstLine).append("\r\n");
            boolean sentCl = false;
            for (String h : headers) {
                String low = h.toLowerCase(Locale.ROOT);
                if (low.startsWith("proxy-connection:") || low.startsWith("connection:") || low.startsWith("transfer-encoding:")) continue;
                if (low.startsWith("content-length:")) {
                    sb.append("Content-Length: ").append(body.length).append("\r\n");
                    sentCl = true;
                } else {
                    sb.append(h).append("\r\n");
                }
            }
            if (!sentCl && (body.length > 0 || keepAlive)) sb.append("Content-Length: ").append(body.length).append("\r\n");
            sb.append("Connection: ").append(keepAlive ? "keep-alive" : "close").append("\r\n\r\n");
            byte[] head = sb.toString().getBytes(StandardCharsets.ISO_8859_1);
            byte[] all = new byte[head.length + body.length];
            System.arraycopy(head, 0, all, 0, head.length);
            System.arraycopy(body, 0, all, head.length, body.length);
            return all;
        }
    }

    // ADB device helpers
    public static void setAdbProxy(String serial, int port) throws IOException, InterruptedException {
        runAdb(serial, "reverse", "tcp:" + port, "tcp:" + port);
        runAdb(serial, "shell", "settings", "put", "global", "http_proxy", "127.0.0.1:" + port);
    }

    public static void clearAdbProxy(String serial, int port) throws IOException, InterruptedException {
        runAdb(serial, "shell", "settings", "put", "global", "http_proxy", ":0");
        runAdb(serial, "reverse", "--remove", "tcp:" + port);
    }

    public static void pushCaCert(String serial, Path cer) throws IOException, InterruptedException {
        runAdb(serial, "push", cer.toString(), "/sdcard/Download/apkspy-ca.cer");
    }

    public static void launchApp(String serial, String pkg) throws IOException, InterruptedException {
        runAdb(serial, "shell", "monkey", "-p", pkg, "-c", "android.intent.category.LAUNCHER", "1");
    }

    private static void runAdb(String serial, String... args) throws IOException, InterruptedException {
        List<String> cmd = new ArrayList<>();
        cmd.add(ApktoolFacade.adb().toString());
        if (serial != null && !serial.isBlank()) { cmd.add("-s"); cmd.add(serial); }
        cmd.addAll(Arrays.asList(args));
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes());
        if (p.waitFor() != 0) throw new IOException("adb failed: " + out);
    }
}
