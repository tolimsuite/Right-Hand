package com.righthand.apps;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.apps.TestAuth.auth;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.asset.service.asset.AssetContentException;
import com.righthand.asset.service.asset.AssetService;
import com.righthand.asset.service.asset.AssetView;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AssetHardeningIntegrationTest {
    private static final int MAX_DOWNLOAD_BYTES = 64;
    private static final byte[] SMALL_IMAGE = "right-hand-small-image".getBytes(UTF_8);
    private static final byte[] LARGE_IMAGE = "0123456789abcdef".repeat(8).getBytes(UTF_8);
    private static final Path STORAGE_ROOT = createStorageRoot();
    private static final AtomicInteger SMALL_REQUESTS = new AtomicInteger();
    private static final AtomicInteger REDIRECT_TARGET_REQUESTS = new AtomicInteger();
    private static HttpServer imageServer;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AssetService assetService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @DynamicPropertySource
    static void assetProperties(DynamicPropertyRegistry registry) {
        registry.add("right-hand.asset.download-enabled", () -> "true");
        registry.add("right-hand.asset.storage-root", () -> STORAGE_ROOT.toString());
        registry.add("right-hand.asset.max-download-bytes", () -> String.valueOf(MAX_DOWNLOAD_BYTES));
        registry.add("right-hand.asset.allowed-hosts", () -> "127.0.0.1");
    }

    @BeforeAll
    static void startImageServer() throws IOException {
        imageServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        imageServer.createContext("/images/small.png", exchange -> {
            SMALL_REQUESTS.incrementAndGet();
            respond(exchange, 200, SMALL_IMAGE);
        });
        imageServer.createContext("/images/large-content-length.png", exchange -> respond(exchange, 200, LARGE_IMAGE));
        imageServer.createContext("/images/large-chunked.png", exchange -> {
            exchange.getResponseHeaders().set("Content-Type", "image/png");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                body.write(LARGE_IMAGE, 0, 32);
                body.flush();
                body.write(LARGE_IMAGE, 32, LARGE_IMAGE.length - 32);
            }
        });
        imageServer.createContext("/images/redirect.png", exchange -> {
            exchange.getResponseHeaders().set("Location", "/images/redirect-target.png");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        imageServer.createContext("/images/redirect-target.png", exchange -> {
            REDIRECT_TARGET_REQUESTS.incrementAndGet();
            respond(exchange, 200, SMALL_IMAGE);
        });
        imageServer.start();
    }

    @AfterAll
    static void stopImageServer() throws IOException {
        if (imageServer != null) {
            imageServer.stop(0);
        }
        try (Stream<Path> paths = Files.walk(STORAGE_ROOT)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }

    @Test
    void downloadWithinLimitIsStored() throws Exception {
        TestActor owner = createActor("asset-hardening-ok");

        AssetView asset = assetService.registerImageAsset(owner.userId(), url("127.0.0.1", "/images/small.png"), 8001L);

        assertThat(asset.hasLocalContent()).isTrue();
        assertThat(asset.sizeBytes()).isEqualTo(SMALL_IMAGE.length);
        assertThat(storedFileNames()).anyMatch(name -> name.equals(storageKey(asset.id())));
    }

    @Test
    void declaredContentLengthAboveLimitIsRejectedWithoutStoring() throws Exception {
        TestActor owner = createActor("asset-hardening-declared");
        List<String> filesBefore = storedFileNames();

        assertDownloadCode(owner, url("127.0.0.1", "/images/large-content-length.png"), "ASSET_DOWNLOAD_TOO_LARGE");

        assertThat(assetCount(owner.userId())).isZero();
        assertThat(storedFileNames()).isEqualTo(filesBefore);
    }

    @Test
    void chunkedContentAboveLimitIsRejectedWithoutStoring() throws Exception {
        TestActor owner = createActor("asset-hardening-chunked");
        List<String> filesBefore = storedFileNames();

        assertDownloadCode(owner, url("127.0.0.1", "/images/large-chunked.png"), "ASSET_DOWNLOAD_TOO_LARGE");

        assertThat(assetCount(owner.userId())).isZero();
        assertThat(storedFileNames()).isEqualTo(filesBefore);
    }

    @Test
    void hostOutsideAllowlistIsRejectedBeforeContactingServer() throws Exception {
        TestActor owner = createActor("asset-hardening-host");
        int requestsBefore = SMALL_REQUESTS.get();
        List<String> filesBefore = storedFileNames();

        assertDownloadCode(owner, url("localhost", "/images/small.png"), "ASSET_DOWNLOAD_HOST_NOT_ALLOWED");

        assertThat(SMALL_REQUESTS.get()).isEqualTo(requestsBefore);
        assertThat(assetCount(owner.userId())).isZero();
        assertThat(storedFileNames()).isEqualTo(filesBefore);
    }

    @Test
    void redirectIsRejectedWithoutFollowing() throws Exception {
        TestActor owner = createActor("asset-hardening-redirect");
        int targetRequestsBefore = REDIRECT_TARGET_REQUESTS.get();
        List<String> filesBefore = storedFileNames();

        assertDownloadCode(owner, url("127.0.0.1", "/images/redirect.png"), "ASSET_DOWNLOAD_REDIRECT_NOT_ALLOWED");

        assertThat(REDIRECT_TARGET_REQUESTS.get()).isEqualTo(targetRequestsBefore);
        assertThat(assetCount(owner.userId())).isZero();
        assertThat(storedFileNames()).isEqualTo(filesBefore);
    }

    @Test
    void foreignKeyFailureRemovesStoredFileAndPropagates() throws Exception {
        List<String> filesBefore = storedFileNames();

        assertThatThrownBy(() -> assetService.registerImageAsset(Long.MAX_VALUE, url("127.0.0.1", "/images/small.png"), 8002L))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(assetCount(Long.MAX_VALUE)).isZero();
        assertThat(storedFileNames()).isEqualTo(filesBefore);
    }

    @Test
    void transactionRollbackAfterSaveRemovesStoredFile() throws Exception {
        TestActor owner = createActor("asset-hardening-rollback");
        List<String> filesBefore = storedFileNames();
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            assetService.registerImageAsset(owner.userId(), url("127.0.0.1", "/images/small.png"), 8003L);
            throw new IllegalStateException("force rollback");
        })).isInstanceOf(IllegalStateException.class).hasMessage("force rollback");

        assertThat(assetCount(owner.userId())).isZero();
        assertThat(storedFileNames()).isEqualTo(filesBefore);
    }

    private void assertDownloadCode(TestActor owner, String url, String code) {
        assertThatThrownBy(() -> assetService.registerImageAsset(owner.userId(), url, 8000L))
                .isInstanceOfSatisfying(AssetContentException.class, exception ->
                        assertThat(exception.code()).isEqualTo(code));
    }

    private int assetCount(long ownerUserId) {
        return jdbcTemplate.queryForObject(
                "select count(*) from rh_asset where owner_user_id = ?", Integer.class, ownerUserId);
    }

    private String storageKey(long assetId) {
        return jdbcTemplate.queryForObject("select storage_key from rh_asset where id = ?", String.class, assetId);
    }

    private static List<String> storedFileNames() throws IOException {
        try (Stream<Path> files = Files.list(STORAGE_ROOT)) {
            return files.map(path -> path.getFileName().toString()).sorted().toList();
        }
    }

    private TestActor createActor(String prefix) throws Exception {
        String subject = prefix + "-" + UUID.randomUUID();
        RequestPostProcessor caller = auth(subject);
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        Number userId = JsonPath.read(me.getResponse().getContentAsString(), "$.id");
        return new TestActor(caller, userId.longValue());
    }

    private static String url(String host, String path) {
        return "http://" + host + ":" + imageServer.getAddress().getPort() + path;
    }

    private static void respond(HttpExchange exchange, int status, byte[] body) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", "image/png");
        exchange.sendResponseHeaders(status, body.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(body);
        }
    }

    private static Path createStorageRoot() {
        try {
            return Files.createTempDirectory("right-hand-asset-hardening-storage-");
        } catch (IOException exception) {
            throw new IllegalStateException("Temporary asset storage directory could not be created.", exception);
        }
    }

    private record TestActor(RequestPostProcessor caller, long userId) {
    }
}
