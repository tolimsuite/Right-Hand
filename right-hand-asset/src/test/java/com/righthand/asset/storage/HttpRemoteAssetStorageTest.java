package com.righthand.asset.storage;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.righthand.asset.configuration.AssetProperties;
import com.righthand.asset.service.asset.AssetContentException;
import com.righthand.asset.service.storage.StoredAsset;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HttpRemoteAssetStorageTest {
    private static final String TOKEN = "remote-storage-secret-token";
    private static final Map<String, StoredObject> OBJECTS = new ConcurrentHashMap<>();
    private static final AtomicInteger OBJECT_REQUESTS = new AtomicInteger();
    private static final AtomicInteger REDIRECT_TARGET_REQUESTS = new AtomicInteger();
    private static volatile int forcedStatus;
    private static volatile boolean redirectObjects;
    private static volatile boolean malformedListing;
    private static volatile String lastAuthorizationHeader;
    private static HttpServer server;

    @BeforeAll
    static void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/objects", exchange -> {
            lastAuthorizationHeader = exchange.getRequestHeaders().getFirst("Authorization");
            if (!("Bearer " + TOKEN).equals(lastAuthorizationHeader)) {
                respond(exchange, 401, "text/plain", "unauthorized".getBytes(UTF_8));
                return;
            }
            String path = exchange.getRequestURI().getPath();
            if (path.equals("/objects") || path.equals("/objects/")) {
                handleListing(exchange);
                return;
            }
            OBJECT_REQUESTS.incrementAndGet();
            if (redirectObjects) {
                exchange.getResponseHeaders().set("Location", "/objects/redirect-target");
                exchange.sendResponseHeaders(302, -1);
                exchange.close();
                return;
            }
            if (forcedStatus != 0) {
                respond(exchange, forcedStatus, "text/plain", "failure".getBytes(UTF_8));
                return;
            }
            String key = path.substring("/objects/".length());
            String method = exchange.getRequestMethod();
            if ("PUT".equals(method)) {
                byte[] body = exchange.getRequestBody().readAllBytes();
                String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
                OBJECTS.put(key, new StoredObject(body, contentType, Instant.now()));
                exchange.sendResponseHeaders(201, -1);
                exchange.close();
            } else if ("GET".equals(method)) {
                StoredObject stored = OBJECTS.get(key);
                if (stored == null) {
                    exchange.sendResponseHeaders(404, -1);
                    exchange.close();
                } else {
                    respond(exchange, 200, stored.contentType(), stored.bytes());
                }
            } else if ("DELETE".equals(method)) {
                StoredObject removed = OBJECTS.remove(key);
                exchange.sendResponseHeaders(removed == null ? 404 : 204, -1);
                exchange.close();
            } else {
                respond(exchange, 405, "text/plain", "method not allowed".getBytes(UTF_8));
            }
        });
        server.createContext("/objects/redirect-target", exchange -> {
            REDIRECT_TARGET_REQUESTS.incrementAndGet();
            respond(exchange, 200, "image/png", "redirected".getBytes(UTF_8));
        });
        server.start();
    }

    @AfterAll
    static void stopServer() {
        server.stop(0);
    }

    @BeforeEach
    void resetServerState() {
        OBJECTS.clear();
        OBJECT_REQUESTS.set(0);
        REDIRECT_TARGET_REQUESTS.set(0);
        forcedStatus = 0;
        redirectObjects = false;
        malformedListing = false;
        lastAuthorizationHeader = null;
    }

    @Test
    void storesLoadsListsAndDeletesContentWithBearerToken() {
        HttpRemoteAssetStorage storage = storage(List.of("127.0.0.1"));
        byte[] content = "remote-asset-content".getBytes(UTF_8);

        StoredAsset stored = storage.store(content, "image/png");

        assertThat(stored.storageKey()).matches("[0-9a-f-]{36}");
        assertThat(stored.contentType()).isEqualTo("image/png");
        assertThat(stored.sizeBytes()).isEqualTo(content.length);
        assertThat(stored.sha256()).isNotBlank();
        assertThat(lastAuthorizationHeader).isEqualTo("Bearer " + TOKEN);
        assertThat(OBJECTS.get(stored.storageKey()).bytes()).isEqualTo(content);
        assertThat(OBJECTS.get(stored.storageKey()).contentType()).isEqualTo("image/png");

        assertThat(storage.load(stored.storageKey())).contains(content);
        assertThat(storage.listStoredFiles())
                .extracting(file -> file.storageKey())
                .containsExactly(stored.storageKey());

        storage.delete(stored.storageKey());
        assertThat(storage.load(stored.storageKey())).isEmpty();
        assertThat(storage.listStoredFiles()).isEmpty();
        assertThatCode(() -> storage.delete(stored.storageKey())).doesNotThrowAnyException();
    }

    @Test
    void missingContentLoadsAsEmpty() {
        HttpRemoteAssetStorage storage = storage(List.of());

        assertThat(storage.load(UUID.randomUUID().toString())).isEmpty();
    }

    @Test
    void rejectsRedirectsWithoutFollowingThem() {
        HttpRemoteAssetStorage storage = storage(List.of());
        redirectObjects = true;

        assertContentCode("ASSET_STORAGE_REDIRECT_NOT_ALLOWED",
                () -> storage.load(UUID.randomUUID().toString()));
        assertContentCode("ASSET_STORAGE_REDIRECT_NOT_ALLOWED",
                () -> storage.store("content".getBytes(UTF_8), "image/png"));
        assertContentCode("ASSET_STORAGE_REDIRECT_NOT_ALLOWED",
                () -> storage.delete(UUID.randomUUID().toString()));
        assertThat(REDIRECT_TARGET_REQUESTS.get()).isZero();
    }

    @Test
    void rejectsBaseUrlHostOutsideRemoteAllowlistAtStartup() {
        AssetProperties properties = remoteProperties(List.of("cdn.example.test"));

        assertThatThrownBy(() -> new HttpRemoteAssetStorage(properties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not allowed");
        assertThat(OBJECT_REQUESTS.get()).isZero();
    }

    @Test
    void rejectsNonHttpBaseUrlAtStartup() {
        AssetProperties ftpProperties = remoteProperties(List.of());
        ftpProperties.getRemote().setBaseUrl("ftp://127.0.0.1/objects");
        AssetProperties userInfoProperties = remoteProperties(List.of());
        userInfoProperties.getRemote().setBaseUrl("http://user:secret@127.0.0.1:" + port() + "/objects");

        assertThatThrownBy(() -> new HttpRemoteAssetStorage(ftpProperties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("http");
        assertThatThrownBy(() -> new HttpRemoteAssetStorage(userInfoProperties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("user info");
    }

    @Test
    void rejectsInvalidStorageKeysBeforeContactingServer() {
        HttpRemoteAssetStorage storage = storage(List.of());

        assertContentCode("ASSET_STORAGE_KEY_INVALID", () -> storage.load("../escape"));
        assertContentCode("ASSET_STORAGE_KEY_INVALID", () -> storage.delete("not-a-uuid"));
        assertThat(OBJECT_REQUESTS.get()).isZero();
    }

    @Test
    void reportsRemoteFailuresWithoutLeakingToken() {
        HttpRemoteAssetStorage storage = storage(List.of());
        forcedStatus = 500;

        AssetContentException loadFailure = captureContentFailure(
                () -> storage.load(UUID.randomUUID().toString()));
        AssetContentException storeFailure = captureContentFailure(
                () -> storage.store("content".getBytes(UTF_8), "image/png"));
        AssetContentException deleteFailure = captureContentFailure(
                () -> storage.delete(UUID.randomUUID().toString()));

        assertThat(loadFailure.code()).isEqualTo("ASSET_STORAGE_READ_FAILED");
        assertThat(storeFailure.code()).isEqualTo("ASSET_STORAGE_WRITE_FAILED");
        assertThat(deleteFailure.code()).isEqualTo("ASSET_STORAGE_DELETE_FAILED");
        for (AssetContentException failure : List.of(loadFailure, storeFailure, deleteFailure)) {
            assertThat(failure.getMessage()).doesNotContain(TOKEN);
            Throwable cause = failure.getCause();
            assertThat(cause == null ? "" : String.valueOf(cause.getMessage())).doesNotContain(TOKEN);
        }
    }

    @Test
    void rejectsMalformedListingResponse() {
        HttpRemoteAssetStorage storage = storage(List.of());
        malformedListing = true;

        assertContentCode("ASSET_STORAGE_LIST_FAILED", storage::listStoredFiles);
    }

    private static void handleListing(HttpExchange exchange) throws IOException {
        String body;
        if (malformedListing) {
            body = "[{\"key\":\"not-a-uuid\",\"lastModified\":\"2026-01-01T00:00:00Z\"}]";
        } else {
            body = OBJECTS.entrySet().stream()
                    .map(entry -> "{\"key\":\"" + entry.getKey() + "\",\"lastModified\":\""
                            + entry.getValue().lastModified() + "\"}")
                    .collect(Collectors.joining(",", "[", "]"));
        }
        respond(exchange, 200, "application/json", body.getBytes(UTF_8));
    }

    private static void respond(HttpExchange exchange, int status, String contentType, byte[] body)
            throws IOException {
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(status, body.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(body);
        }
    }

    private static HttpRemoteAssetStorage storage(List<String> allowedHosts) {
        return new HttpRemoteAssetStorage(remoteProperties(allowedHosts));
    }

    private static AssetProperties remoteProperties(List<String> allowedHosts) {
        AssetProperties properties = new AssetProperties();
        properties.getRemote().setBaseUrl("http://127.0.0.1:" + port() + "/objects");
        properties.getRemote().setToken(TOKEN);
        properties.getRemote().setAllowedHosts(allowedHosts);
        return properties;
    }

    private static int port() {
        return server.getAddress().getPort();
    }

    private static AssetContentException captureContentFailure(
            org.assertj.core.api.ThrowableAssert.ThrowingCallable callable) {
        try {
            callable.call();
        } catch (AssetContentException exception) {
            return exception;
        } catch (Throwable other) {
            throw new AssertionError("Expected AssetContentException but got " + other, other);
        }
        throw new AssertionError("Expected AssetContentException");
    }

    private static void assertContentCode(String code,
            org.assertj.core.api.ThrowableAssert.ThrowingCallable callable) {
        assertThatThrownBy(callable)
                .isInstanceOfSatisfying(AssetContentException.class, exception ->
                        assertThat(exception.code()).isEqualTo(code));
    }

    private record StoredObject(byte[] bytes, String contentType, Instant lastModified) {
    }
}
