package com.righthand.asset.storage;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.righthand.asset.configuration.AssetProperties;
import com.righthand.asset.service.asset.AssetContentException;
import com.righthand.asset.service.storage.DownloadedContent;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class HttpAssetDownloaderTest {
    private static final int MAX_DOWNLOAD_BYTES = 32;
    private static final byte[] AT_LIMIT_BODY = "0123456789abcdef0123456789abcdef".getBytes(UTF_8);
    private static final byte[] OVER_LIMIT_BODY =
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef".getBytes(UTF_8);
    private static final AtomicInteger OK_REQUESTS = new AtomicInteger();
    private static final AtomicInteger REDIRECT_TARGET_REQUESTS = new AtomicInteger();
    private static HttpServer server;

    @BeforeAll
    static void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/images/ok", exchange -> {
            OK_REQUESTS.incrementAndGet();
            respond(exchange, 200, AT_LIMIT_BODY);
        });
        server.createContext("/images/declared-large", exchange -> respond(exchange, 200, OVER_LIMIT_BODY));
        server.createContext("/images/chunked-large", exchange -> {
            exchange.getResponseHeaders().set("Content-Type", "image/png");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                body.write(OVER_LIMIT_BODY, 0, 16);
                body.flush();
                body.write(OVER_LIMIT_BODY, 16, OVER_LIMIT_BODY.length - 16);
            }
        });
        server.createContext("/images/redirect", exchange -> {
            exchange.getResponseHeaders().set("Location", "/images/redirect-target");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        server.createContext("/images/redirect-target", exchange -> {
            REDIRECT_TARGET_REQUESTS.incrementAndGet();
            respond(exchange, 200, AT_LIMIT_BODY);
        });
        server.createContext("/images/missing", exchange -> {
            exchange.sendResponseHeaders(404, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterAll
    static void stopServer() {
        server.stop(0);
    }

    @Test
    void acceptsContentAtExactLimit() {
        DownloadedContent content = downloader(List.of()).download(url("/images/ok"));

        assertThat(content.bytes()).isEqualTo(AT_LIMIT_BODY);
        assertThat(content.contentType()).isEqualTo("image/png");
    }

    @Test
    void rejectsDeclaredContentLengthAboveLimit() {
        assertDownloadCode("ASSET_DOWNLOAD_TOO_LARGE", () -> downloader(List.of()).download(url("/images/declared-large")));
    }

    @Test
    void rejectsChunkedContentAboveLimit() {
        assertDownloadCode("ASSET_DOWNLOAD_TOO_LARGE", () -> downloader(List.of()).download(url("/images/chunked-large")));
    }

    @Test
    void rejectsRedirectWithoutContactingTarget() {
        int requestsBefore = REDIRECT_TARGET_REQUESTS.get();

        assertDownloadCode("ASSET_DOWNLOAD_REDIRECT_NOT_ALLOWED",
                () -> downloader(List.of()).download(url("/images/redirect")));

        assertThat(REDIRECT_TARGET_REQUESTS.get()).isEqualTo(requestsBefore);
    }

    @Test
    void rejectsHostOutsideAllowlistBeforeContactingServer() {
        int requestsBefore = OK_REQUESTS.get();

        assertDownloadCode("ASSET_DOWNLOAD_HOST_NOT_ALLOWED",
                () -> downloader(List.of("cdn.example.test")).download(url("/images/ok")));

        assertThat(OK_REQUESTS.get()).isEqualTo(requestsBefore);
    }

    @Test
    void acceptsExactHostInAllowlist() {
        DownloadedContent content = downloader(List.of("127.0.0.1")).download(url("/images/ok"));

        assertThat(content.bytes()).isEqualTo(AT_LIMIT_BODY);
    }

    @Test
    void reportsMissingContentAsDownloadFailure() {
        assertThatThrownBy(() -> downloader(List.of()).download(url("/images/missing")))
                .isInstanceOfSatisfying(AssetContentException.class, exception -> {
                    assertThat(exception.code()).isEqualTo("ASSET_DOWNLOAD_FAILED");
                    assertThat(exception).hasMessageContaining("404");
                });
    }

    @Test
    void rejectsNonPositiveMaxDownloadBytesAtStartup() {
        AssetProperties properties = new AssetProperties();
        properties.setMaxDownloadBytes(0);

        assertThatThrownBy(() -> new HttpAssetDownloader(properties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("max-download-bytes");
    }

    @Test
    void defaultMaxDownloadBytesIsFiftyMiB() {
        AssetProperties properties = new AssetProperties();

        assertThat(properties.getMaxDownloadBytes()).isEqualTo(50L * 1024 * 1024);
        assertThat(properties.getAllowedHosts()).isEmpty();
        assertThatCode(() -> new HttpAssetDownloader(properties)).doesNotThrowAnyException();
    }

    private static HttpAssetDownloader downloader(List<String> allowedHosts) {
        AssetProperties properties = new AssetProperties();
        properties.setMaxDownloadBytes(MAX_DOWNLOAD_BYTES);
        properties.setAllowedHosts(allowedHosts);
        return new HttpAssetDownloader(properties);
    }

    private static String url(String path) {
        return "http://127.0.0.1:" + server.getAddress().getPort() + path;
    }

    private static void assertDownloadCode(String code, ThrowingCallable callable) {
        assertThatThrownBy(callable)
                .isInstanceOfSatisfying(AssetContentException.class, exception ->
                        assertThat(exception.code()).isEqualTo(code));
    }

    private static void respond(HttpExchange exchange, int status, byte[] body) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", "image/png");
        exchange.sendResponseHeaders(status, body.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(body);
        }
    }
}
