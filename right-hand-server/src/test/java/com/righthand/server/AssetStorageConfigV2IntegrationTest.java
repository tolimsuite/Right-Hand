package com.righthand.server;

import static com.righthand.server.TestJwt.auth;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AssetStorageConfigV2IntegrationTest {
    private static final Path STORAGE_ROOT = createStorageRoot();
    private static final String REMOTE_TOKEN = "asset-storage-v2-secret-token";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void assetProperties(DynamicPropertyRegistry registry) {
        registry.add(
                "spring.datasource.url",
                () -> "jdbc:h2:mem:right_hand_asset_storage_config_v2;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        registry.add("right-hand.asset.download-enabled", () -> "false");
        registry.add("right-hand.asset.cleanup-enabled", () -> "false");
        registry.add("right-hand.asset.storage-root", () -> STORAGE_ROOT.toString());
    }

    @BeforeEach
    void resetStoredConfig() {
        jdbcTemplate.update("delete from rh_asset_storage_config");
    }

    @AfterAll
    static void removeStorage() throws IOException {
        if (!Files.exists(STORAGE_ROOT)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(STORAGE_ROOT)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }

    @Test
    void adminReadsAndSavesStorageConfigurationWithoutLeakingSecrets() throws Exception {
        TestActor admin = createAdmin();
        mockMvc.perform(get("/api/v1/asset-storage-config").with(admin.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("LOCAL"))
                .andExpect(jsonPath("$.effectiveProvider").value("LOCAL"))
                .andExpect(jsonPath("$.localRoot").value(STORAGE_ROOT.toString()))
                .andExpect(jsonPath("$.effectiveLocalRoot").value(STORAGE_ROOT.toString()))
                .andExpect(jsonPath("$.restartRequired").value(false))
                .andExpect(jsonPath("$.tokenConfigured").value(false))
                .andExpect(jsonPath("$.maxUploadBytes").isNumber());
        mockMvc.perform(get("/api/v1/asset-storage-config")
                        .with(auth("storage-v2-user-" + UUID.randomUUID(), "asset:read")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/asset-storage-config"))
                .andExpect(status().isUnauthorized());

        MvcResult saved = mockMvc.perform(put("/api/v1/asset-storage-config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"HTTP_REMOTE\","
                                + "\"localRoot\":\"/var/lib/right-hand/assets\","
                                + "\"remoteBaseUrl\":\"https://storage.example.test/objects\","
                                + "\"remoteToken\":\"" + REMOTE_TOKEN + "\","
                                + "\"remoteAllowedHosts\":[\"storage.example.test\"],"
                                + "\"maxUploadBytes\":2048,"
                                + "\"allowedContentTypes\":[\"image/png\"],"
                                + "\"downloadEnabled\":false}")
                        .with(admin.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("HTTP_REMOTE"))
                .andExpect(jsonPath("$.localRoot").value("/var/lib/right-hand/assets"))
                .andExpect(jsonPath("$.remoteBaseUrl").value("https://storage.example.test/objects"))
                .andExpect(jsonPath("$.remoteAllowedHosts[0]").value("storage.example.test"))
                .andExpect(jsonPath("$.maxUploadBytes").value(2048))
                .andExpect(jsonPath("$.allowedContentTypes[0]").value("image/png"))
                .andExpect(jsonPath("$.downloadEnabled").value(false))
                .andExpect(jsonPath("$.tokenConfigured").value(true))
                .andExpect(jsonPath("$.effectiveProvider").value("LOCAL"))
                .andExpect(jsonPath("$.restartRequired").value(true))
                .andReturn();
        assertThat(saved.getResponse().getContentAsString()).doesNotContain(REMOTE_TOKEN);
        assertThat(jdbcTemplate.queryForObject(
                "select remote_token from rh_asset_storage_config where id = 1", String.class))
                .isEqualTo(REMOTE_TOKEN);
        assertThat(jdbcTemplate.queryForObject(
                "select remote_token from rh_asset_storage_config where id = 1", String.class))
                .isNotBlank();

        mockMvc.perform(get("/api/v1/asset-storage-config").with(admin.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("HTTP_REMOTE"))
                .andExpect(jsonPath("$.maxUploadBytes").value(2048))
                .andExpect(jsonPath("$.tokenConfigured").value(true));

        mockMvc.perform(get("/api/v1/asset-storage-config/local-root").with(admin.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.localRoot").value("/var/lib/right-hand/assets"))
                .andExpect(jsonPath("$.effectiveLocalRoot").value(STORAGE_ROOT.toString()))
                .andExpect(jsonPath("$.restartRequired").value(true));
        mockMvc.perform(put("/api/v1/asset-storage-config/local-root")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"localRoot\":\"/srv/right-hand/assets\"}")
                        .with(admin.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.localRoot").value("/srv/right-hand/assets"))
                .andExpect(jsonPath("$.effectiveLocalRoot").value(STORAGE_ROOT.toString()));

        mockMvc.perform(put("/api/v1/asset-storage-config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"FTP\"}")
                        .with(admin.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_STORAGE_PROVIDER"));
        mockMvc.perform(put("/api/v1/asset-storage-config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remoteBaseUrl\":\"ftp://storage.example.test\"}")
                        .with(admin.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REMOTE_BASE_URL"));
        mockMvc.perform(put("/api/v1/asset-storage-config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"maxUploadBytes\":0}")
                        .with(admin.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void savedUploadRulesApplyToMultipartUploads() throws Exception {
        TestActor admin = createAdmin("asset:upload", "asset:read");
        mockMvc.perform(put("/api/v1/asset-storage-config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"maxUploadBytes\":512,\"allowedContentTypes\":[\"image/png\"]}")
                        .with(admin.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maxUploadBytes").value(512));

        mockMvc.perform(multipart("/api/v1/assets/upload")
                        .file(new MockMultipartFile("file", "large.png", "image/png", new byte[513]))
                        .with(admin.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ASSET_UPLOAD_TOO_LARGE"));
        mockMvc.perform(multipart("/api/v1/assets/upload")
                        .file(new MockMultipartFile("file", "notes.txt", "text/plain", "hello".getBytes(UTF_8)))
                        .with(admin.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_ASSET_CONTENT_TYPE"));
        mockMvc.perform(multipart("/api/v1/assets/upload")
                        .file(new MockMultipartFile("file", "ok.png", "image/png", "small".getBytes(UTF_8)))
                        .with(admin.caller()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.contentType").value("image/png"));
    }

    private TestActor createAdmin(String... extraPermissions) throws Exception {
        String[] permissions = new String[extraPermissions.length + 1];
        permissions[0] = "asset:storage:manage";
        System.arraycopy(extraPermissions, 0, permissions, 1, extraPermissions.length);
        return createActor("admin-subject", permissions);
    }

    private TestActor createActor(String subject, String... permissions) throws Exception {
        JwtRequestPostProcessor caller = auth(subject, permissions);
        MvcResult me = mockMvc.perform(get("/api/v1/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        Number userId = JsonPath.read(me.getResponse().getContentAsString(), "$.id");
        return new TestActor(caller, userId.longValue());
    }

    private static Path createStorageRoot() {
        try {
            return Files.createTempDirectory("right-hand-asset-storage-config-v2-storage-");
        } catch (IOException exception) {
            throw new IllegalStateException("Temporary asset storage directory could not be created.", exception);
        }
    }

    private record TestActor(JwtRequestPostProcessor caller, long userId) {
    }
}
