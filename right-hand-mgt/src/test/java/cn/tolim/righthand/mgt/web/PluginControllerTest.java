package cn.tolim.righthand.mgt.web;

import cn.tolim.righthand.plugin.protocol.PluginPackageStore;
import cn.tolim.righthand.plugin.protocol.ProtocolRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;

class PluginControllerTest {

    private static final byte[] SOURCE = "protocol source v1".getBytes(StandardCharsets.UTF_8);
    private static final byte[] OTHER_SOURCE = "protocol source v2".getBytes(StandardCharsets.UTF_8);

    @TempDir
    private Path root;

    private PluginPackageStore store;
    private ProtocolRegistry registry;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        store = new PluginPackageStore(root, Clock.fixed(Instant.parse("2026-12-11T00:00:00Z"), ZoneOffset.UTC));
        registry = new ProtocolRegistry();
        mockMvc = MockMvcBuilders
                .standaloneSetup(new PluginController(store, registry))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(new RequestContextFilter())
                .build();
    }

    @Test
    void installStoresThePackageAndReturnsTheCreatedResource() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/plugins")
                        .contentType(APPLICATION_JSON)
                        .content(installBody("canvas-bridge", "1.0.0", SOURCE)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/apis/right-hand.tolim.cn/v1/plugins/canvas-bridge/1.0.0"))
                .andExpect(jsonPath("$.name").value("canvas-bridge"))
                .andExpect(jsonPath("$.version").value("1.0.0"))
                .andExpect(jsonPath("$.sha256").value(sha256(SOURCE)))
                .andExpect(jsonPath("$.enabled").value(false));

        assertFalse(store.find("canvas-bridge", "1.0.0").enabled());
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/plugins/canvas-bridge/1.0.0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sha256").value(sha256(SOURCE)));
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/plugins"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].name").value("canvas-bridge"))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.hasNext").value(false));
    }

    @Test
    void installRegistersTheManifestAsAnInactiveProtocol() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/plugins")
                        .contentType(APPLICATION_JSON)
                        .content(installBody("canvas-bridge", "1.0.0", SOURCE)))
                .andExpect(status().isCreated());

        assertTrue(registry.find("canvas-bridge").isEmpty());
        assertTrue(registry.list().stream().anyMatch(manifest -> !manifest.enabled()));
    }

    @Test
    void installRejectsAChecksumMismatch() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/plugins")
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"canvas-bridge\",\"version\":\"1.0.0\",\"sha256\":\""
                                + sha256(OTHER_SOURCE) + "\",\"sourceBase64\":\""
                                + Base64.getEncoder().encodeToString(SOURCE) + "\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("PLUGIN_4013"));
    }

    @Test
    void installRejectsAnInvalidBase64Payload() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/plugins")
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"canvas-bridge\",\"version\":\"1.0.0\",\"sha256\":\""
                                + sha256(SOURCE) + "\",\"sourceBase64\":\"not base64!\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void installRejectsAMissingName() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/plugins")
                        .contentType(APPLICATION_JSON)
                        .content("{\"version\":\"1.0.0\",\"sha256\":\"" + sha256(SOURCE)
                                + "\",\"sourceBase64\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void listReturnsInstalledPackagesNewestFirst() throws Exception {
        install("1.0.0", SOURCE);
        install("1.1.0", OTHER_SOURCE);
        install("2.0.0", "protocol source v3".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/plugins"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].version").value("2.0.0"))
                .andExpect(jsonPath("$.items[1].version").value("1.1.0"))
                .andExpect(jsonPath("$.items[2].version").value("1.0.0"))
                .andExpect(jsonPath("$.total").value(3));
    }

    @Test
    void listPaginatesTheInstalledPackages() throws Exception {
        install("1.0.0", SOURCE);
        install("1.1.0", OTHER_SOURCE);
        install("2.0.0", "protocol source v3".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/plugins").param("page", "0").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].version").value("2.0.0"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.hasNext").value(true));
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/plugins").param("page", "1").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].version").value("1.0.0"))
                .andExpect(jsonPath("$.hasNext").value(false));
    }

    @Test
    void listRejectsANonNumericPage() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/plugins").param("page", "first"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void findRejectsAnUnknownPackage() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/plugins/canvas-bridge/9.9.9"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PLUGIN_4011"));
    }

    private void install(String version, byte[] source) {
        store.install("canvas-bridge", version, sha256(source), source);
    }

    private static String installBody(String name, String version, byte[] source) {
        return "{\"name\":\"" + name + "\",\"version\":\"" + version + "\",\"sha256\":\"" + sha256(source)
                + "\",\"sourceBase64\":\"" + Base64.getEncoder().encodeToString(source) + "\"}";
    }

    private static String sha256(byte[] source) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(source));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
