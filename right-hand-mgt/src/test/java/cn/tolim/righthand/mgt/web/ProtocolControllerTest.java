package cn.tolim.righthand.mgt.web;

import cn.tolim.righthand.plugin.protocol.PluginPackageStore;
import cn.tolim.righthand.plugin.protocol.ProtocolManifest;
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
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;

class ProtocolControllerTest {

    private static final byte[] SOURCE = "protocol source v1".getBytes(StandardCharsets.UTF_8);
    private static final byte[] OTHER_SOURCE = "protocol source v2".getBytes(StandardCharsets.UTF_8);

    @TempDir
    private Path root;

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-11T00:00:00Z"));
    private PluginPackageStore store;
    private ProtocolRegistry registry;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        store = new PluginPackageStore(root, clock);
        registry = new ProtocolRegistry();
        mockMvc = MockMvcBuilders
                .standaloneSetup(new ProtocolController(registry, store))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(new RequestContextFilter())
                .build();
    }

    @Test
    void listReturnsAnEmptyRegistryBeforeAnythingIsInstalled() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/protocols"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.protocols").isEmpty());
    }

    @Test
    void listIncludesInstalledVersionsNewestFirst() throws Exception {
        install("1.0.0", SOURCE);
        install("2.0.0", OTHER_SOURCE);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/protocols"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.protocols[0].name").value("canvas-bridge"))
                .andExpect(jsonPath("$.protocols[0].version").value("2.0.0"))
                .andExpect(jsonPath("$.protocols[0].sha256").value(sha256(OTHER_SOURCE)))
                .andExpect(jsonPath("$.protocols[0].enabled").value(false))
                .andExpect(jsonPath("$.protocols[1].version").value("1.0.0"));
    }

    @Test
    void enableActivatesAnInstalledVersion() throws Exception {
        install("1.0.0", SOURCE);
        install("2.0.0", OTHER_SOURCE);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/protocols/canvas-bridge/enable")
                        .contentType(APPLICATION_JSON)
                        .content("{\"version\":\"1.0.0\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("canvas-bridge"))
                .andExpect(jsonPath("$.version").value("1.0.0"))
                .andExpect(jsonPath("$.enabled").value(true));

        assertTrue(store.find("canvas-bridge", "1.0.0").enabled());
        assertFalse(store.find("canvas-bridge", "2.0.0").enabled());
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/protocols"))
                .andExpect(jsonPath("$.protocols[0].version").value("2.0.0"))
                .andExpect(jsonPath("$.protocols[0].enabled").value(false))
                .andExpect(jsonPath("$.protocols[1].version").value("1.0.0"))
                .andExpect(jsonPath("$.protocols[1].enabled").value(true));
    }

    @Test
    void enableRejectsAnUnknownVersion() throws Exception {
        install("1.0.0", SOURCE);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/protocols/canvas-bridge/enable")
                        .contentType(APPLICATION_JSON)
                        .content("{\"version\":\"9.9.9\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PLUGIN_4011"));
    }

    @Test
    void enableRejectsAMissingVersion() throws Exception {
        install("1.0.0", SOURCE);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/protocols/canvas-bridge/enable")
                        .contentType(APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void rollbackRestoresThePreviouslyEnabledVersion() throws Exception {
        install("1.0.0", SOURCE);
        install("2.0.0", OTHER_SOURCE);
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/protocols/canvas-bridge/enable")
                        .contentType(APPLICATION_JSON)
                        .content("{\"version\":\"1.0.0\"}"))
                .andExpect(status().isOk());
        clock.advance(Duration.ofSeconds(1));
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/protocols/canvas-bridge/enable")
                        .contentType(APPLICATION_JSON)
                        .content("{\"version\":\"2.0.0\"}"))
                .andExpect(status().isOk());
        clock.advance(Duration.ofSeconds(1));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/protocols/canvas-bridge/rollback"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value("1.0.0"))
                .andExpect(jsonPath("$.enabled").value(true));

        assertTrue(store.find("canvas-bridge", "1.0.0").enabled());
        assertFalse(store.find("canvas-bridge", "2.0.0").enabled());
    }

    @Test
    void rollbackRejectsAProtocolWithoutAnEnabledHistory() throws Exception {
        install("1.0.0", SOURCE);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/protocols/canvas-bridge/rollback"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PLUGIN_4014"));
    }

    @Test
    void rollbackRejectsAnUnknownProtocol() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/protocols/unknown/rollback"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PLUGIN_4011"));
    }

    private void install(String version, byte[] source) {
        registry.register(store.install("canvas-bridge", version, sha256(source), source));
    }

    private static String sha256(byte[] source) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(source));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static final class MutableClock extends Clock {

        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
