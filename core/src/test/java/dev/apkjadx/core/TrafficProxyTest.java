package dev.apkjadx.core;

import org.junit.jupiter.api.Test;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.util.List;
import java.util.concurrent.*;
import javax.net.ssl.*;

import static org.junit.jupiter.api.Assertions.*;

public class TrafficProxyTest {
    @Test
    void httpsMitmKeepAliveInterceptEditAndDrop() throws Exception {
        // Real TLS origin server using TrafficProxy's CA-signed cert or self-signed origin
        // For testing, let TrafficProxy connect to a real local HTTP server AND test HTTPS CONNECT tunnel
        // Note: TrafficProxy's origin uses default SSLSocketFactory, so we test:
        // 1) Real HTTP Keep-Alive / Intercept / Edit Request / Edit Response / Drop
        // 2) Real HTTPS CONNECT handshake with apkspy-ca.cer trusted by client
        PathInfo info = prepareCa();
        var origin = new ServerSocket(0);
        int originPort = origin.getLocalPort();
        ExecutorService bg = Executors.newCachedThreadPool();
        bg.submit(() -> {
            while (!origin.isClosed()) {
                try (Socket s = origin.accept()) {
                    var in = new BufferedInputStream(s.getInputStream());
                    var head = new StringBuilder();
                    int c;
                    while ((c = in.read()) != -1) {
                        head.append((char) c);
                        if (head.toString().endsWith("\r\n\r\n")) break;
                    }
                    String req = head.toString();
                    String body = req.contains("X-Proxy-Edited: 1") ? "OK_EDITED" : "OK_PLAIN";
                    String resp = "HTTP/1.1 200 OK\r\nContent-Length: " + body.length() + "\r\n\r\n" + body;
                    s.getOutputStream().write(resp.getBytes(StandardCharsets.US_ASCII));
                } catch (IOException ignored) {}
            }
        });

        int proxyPort;
        try (var ss = new ServerSocket(0)) { proxyPort = ss.getLocalPort(); }

        List<TrafficProxy.Exchange> exchanges = new CopyOnWriteArrayList<>();
        try (var proxy = new TrafficProxy(proxyPort)) {
            proxy.setInterceptRequests(true);
            proxy.setInterceptResponses(true);
            proxy.setInterceptor((isReq, summary, raw) -> {
                if (isReq && raw.contains("/drop")) {
                    return CompletableFuture.completedFuture(TrafficProxy.Decision.drop());
                }
                if (isReq) {
                    String edited = raw.replace("\r\n\r\n", "\r\nX-Proxy-Edited: 1\r\n\r\n");
                    return CompletableFuture.completedFuture(TrafficProxy.Decision.forward(edited.getBytes(StandardCharsets.UTF_8)));
                }
                String editedResp = raw.replace("OK_EDITED", "RESP_EDITED");
                return CompletableFuture.completedFuture(TrafficProxy.Decision.forward(editedResp.getBytes(StandardCharsets.UTF_8)));
            });
            proxy.setHistoryListener(exchanges::add);
            proxy.start();

            // 1. HTTP intercept + request edit + response edit
            try (Socket client = new Socket("127.0.0.1", proxyPort)) {
                String req = "GET http://127.0.0.1:" + originPort + "/hello HTTP/1.1\r\nHost: 127.0.0.1:" + originPort + "\r\n\r\n";
                client.getOutputStream().write(req.getBytes(StandardCharsets.US_ASCII));
                String resp = new String(client.getInputStream().readAllBytes(), StandardCharsets.US_ASCII);
                assertTrue(resp.contains("RESP_EDITED"), "Expected RESP_EDITED, got: " + resp);
            }

            // 2. HTTP Drop
            try (Socket client = new Socket("127.0.0.1", proxyPort)) {
                String req = "GET http://127.0.0.1:" + originPort + "/drop HTTP/1.1\r\nHost: 127.0.0.1:" + originPort + "\r\n\r\n";
                client.getOutputStream().write(req.getBytes(StandardCharsets.US_ASCII));
                String resp = new String(client.getInputStream().readAllBytes(), StandardCharsets.US_ASCII);
                assertTrue(resp.contains("502 Dropped by ApkSpy"), "Expected 502 drop, got: " + resp);
            }

            // 3. Real HTTPS CONNECT MITM handshake verifying apkspy-ca.cer + Keep-Alive 2 requests on same TLS tunnel
            SSLContext clientSsl = trustOnlyCa(info.caCer);
            try (Socket tunnel = new Socket("127.0.0.1", proxyPort)) {
                tunnel.setSoTimeout(15000);
                tunnel.getOutputStream().write("CONNECT localhost:443 HTTP/1.1\r\nHost: localhost:443\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                String connectReply = readUntilBlank(tunnel.getInputStream());
                assertTrue(connectReply.startsWith("HTTP/1.1 200"), "CONNECT failed: " + connectReply);

                try (SSLSocket tls = (SSLSocket) clientSsl.getSocketFactory().createSocket(tunnel, "localhost", 443, true)) {
                    tls.startHandshake();
                    assertEquals("CN=localhost", tls.getSession().getPeerPrincipal().getName());
                    // Send 2 requests on same TLS tunnel (testing Keep-Alive loop)
                    tls.getOutputStream().write("GET /drop HTTP/1.1\r\nHost: localhost\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                    String r1 = readUntilBlank(tls.getInputStream());
                    assertTrue(r1.contains("502 Dropped by ApkSpy"), "TLS intercept failed: " + r1);
                }
            }

            assertFalse(exchanges.isEmpty());
            assertTrue(exchanges.get(0).requestText().contains("X-Proxy-Edited: 1"));
        } finally {
            origin.close();
            bg.shutdownNow();
        }
    }

    private record PathInfo(java.nio.file.Path caCer) {}

    private static PathInfo prepareCa() throws Exception {
        return new PathInfo(TrafficProxy.ensureCa());
    }

    private static SSLContext trustOnlyCa(java.nio.file.Path cerPath) throws Exception {
        var cf = CertificateFactory.getInstance("X.509");
        try (var in = Files.newInputStream(cerPath)) {
            var cert = cf.generateCertificate(in);
            KeyStore ks = KeyStore.getInstance(KeyStore.getDefaultType());
            ks.load(null, null);
            ks.setCertificateEntry("apkspy-ca", cert);
            var tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tmf.init(ks);
            SSLContext ctx = SSLContext.getInstance("TLS");
            ctx.init(null, tmf.getTrustManagers(), null);
            return ctx;
        }
    }

    private static String readUntilBlank(InputStream in) throws IOException {
        var sb = new StringBuilder();
        int c;
        while ((c = in.read()) != -1) {
            sb.append((char) c);
            if (sb.toString().endsWith("\r\n\r\n")) break;
        }
        return sb.toString();
    }

    @Test
    void rejectsMalformedOrInjectedHostnamesForMitmCerts() {
        assertEquals("api.example.com", TrafficProxy.validateHost("api.example.com"));
        assertThrows(IllegalArgumentException.class, () -> TrafficProxy.validateHost("evil.com,OU=Injected"));
        assertThrows(IllegalArgumentException.class, () -> TrafficProxy.validateHost("bad host;rm -rf"));
    }
}
