package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AssetAudioV2IntegrationTest {
    private static final Path STORAGE_ROOT = createStorageRoot();
    private static final byte[] AUDIO_BYTES = "right-hand-audio-v2-content".getBytes(UTF_8);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void assetProperties(DynamicPropertyRegistry registry) {
        registry.add(
                "spring.datasource.url",
                () -> "jdbc:h2:mem:right_hand_asset_audio_v2;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        registry.add("right-hand.asset.download-enabled", () -> "false");
        registry.add("right-hand.asset.cleanup-enabled", () -> "false");
        registry.add("right-hand.asset.storage-root", () -> STORAGE_ROOT.toString());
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
    void audioAssetUploadListRenameAndDeleteFlow() throws Exception {
        TestActor actor = createActor(
                "audio-v2-owner", "asset:upload", "asset:audio:read", "asset:audio:write");
        MvcResult uploaded = mockMvc.perform(multipart(API_PATH + "/audio-assets/upload")
                        .file(new MockMultipartFile("file", "voice.mp3", "audio/mpeg", AUDIO_BYTES))
                        .param("title", "Narration")
                        .param("projectId", "42")
                        .param("episodeId", "7")
                        .param("durationMs", "1234")
                        .param("voiceName", "Warm Female")
                        .param("emotion", "warm")
                        .with(actor.caller()))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.title").value("Narration"))
                .andExpect(jsonPath("$.audioFormat").value("mp3"))
                .andExpect(jsonPath("$.projectId").value(42))
                .andExpect(jsonPath("$.episodeId").value(7))
                .andExpect(jsonPath("$.durationMs").value(1234))
                .andExpect(jsonPath("$.voiceName").value("Warm Female"))
                .andExpect(jsonPath("$.emotion").value("warm"))
                .andExpect(jsonPath("$.sizeBytes").value(AUDIO_BYTES.length))
                .andReturn();
        long audioId = readLong(uploaded, "$.id");
        long assetId = readLong(uploaded, "$.assetId");
        assertThat(readString(uploaded, "$.audioUrl")).isEqualTo(API_PATH + "/assets/" + assetId + "/content");
        assertThat(jdbcTemplate.queryForObject(
                "select storage_key from rh_asset where id = ?", String.class, assetId)).isNotBlank();

        mockMvc.perform(get(API_PATH + "/assets/{assetId}/content", assetId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "audio/mpeg"))
                .andExpect(content().bytes(AUDIO_BYTES));
        mockMvc.perform(get(API_PATH + "/audio-assets")
                        .param("projectId", "42")
                        .param("keyword", "Narration")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) audioId));
        mockMvc.perform(get(API_PATH + "/audio-assets/{audioId}", audioId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Narration"));

        mockMvc.perform(patch(API_PATH + "/audio-assets/{audioId}", audioId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Narration v2\"}")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Narration v2"));
        mockMvc.perform(get(API_PATH + "/audio-assets").param("keyword", "v2").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(patch(API_PATH + "/audio-assets/{audioId}", audioId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"\"}")
                        .with(actor.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        TestActor other = createActor("audio-v2-other", "asset:audio:read");
        mockMvc.perform(get(API_PATH + "/audio-assets/{audioId}", audioId).with(other.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUDIO_ASSET_ACCESS_DENIED"));
        mockMvc.perform(get(API_PATH + "/audio-assets").with(auth("audio-v2-none-" + UUID.randomUUID())))
                .andExpect(status().isForbidden());
        mockMvc.perform(multipart(API_PATH + "/audio-assets/upload")
                        .file(new MockMultipartFile("file", "voice.mp3", "audio/mpeg", AUDIO_BYTES))
                        .with(auth("audio-v2-no-write-" + UUID.randomUUID(), "asset:audio:read")))
                .andExpect(status().isForbidden());
        mockMvc.perform(multipart(API_PATH + "/audio-assets/upload")
                        .file(new MockMultipartFile("file", "notes.txt", "text/plain", AUDIO_BYTES))
                        .with(actor.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ASSET_KIND_CONTENT_TYPE_MISMATCH"));

        mockMvc.perform(delete(API_PATH + "/audio-assets/{audioId}", audioId).with(actor.caller()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(API_PATH + "/audio-assets/{audioId}", audioId).with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("AUDIO_ASSET_NOT_FOUND"));
        mockMvc.perform(get(API_PATH + "/audio-assets").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void referenceAudioUploadListRenameAndDeleteFlow() throws Exception {
        TestActor actor = createActor(
                "reference-audio-v2-owner",
                "asset:upload",
                "asset:reference-audio:read",
                "asset:reference-audio:write");
        MvcResult uploaded = mockMvc.perform(multipart(API_PATH + "/reference-audios/upload")
                        .file(new MockMultipartFile("file", "ref.wav", "audio/wav", AUDIO_BYTES))
                        .param("audioName", "Hero voice")
                        .param("projectId", "55")
                        .param("episodeId", "3")
                        .param("durationMs", "500")
                        .with(actor.caller()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.audioName").value("Hero voice"))
                .andExpect(jsonPath("$.audioFormat").value("wav"))
                .andExpect(jsonPath("$.projectId").value(55))
                .andExpect(jsonPath("$.durationMs").value(500))
                .andExpect(jsonPath("$.fileSize").value(AUDIO_BYTES.length))
                .andReturn();
        long referenceId = readLong(uploaded, "$.id");
        long assetId = readLong(uploaded, "$.assetId");
        assertThat(readString(uploaded, "$.audioUrl")).isEqualTo(API_PATH + "/assets/" + assetId + "/content");

        mockMvc.perform(get(API_PATH + "/reference-audios")
                        .param("projectId", "55")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(get(API_PATH + "/reference-audios/{referenceId}", referenceId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.audioName").value("Hero voice"));
        mockMvc.perform(patch(API_PATH + "/reference-audios/{referenceId}", referenceId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"audioName\":\"Hero voice v2\"}")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.audioName").value("Hero voice v2"));

        TestActor other = createActor("reference-audio-v2-other", "asset:reference-audio:read");
        mockMvc.perform(get(API_PATH + "/reference-audios/{referenceId}", referenceId).with(other.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("REFERENCE_AUDIO_ACCESS_DENIED"));
        mockMvc.perform(get(API_PATH + "/reference-audios")
                        .with(auth("reference-audio-v2-none-" + UUID.randomUUID())))
                .andExpect(status().isForbidden());
        mockMvc.perform(multipart(API_PATH + "/reference-audios/upload")
                        .file(new MockMultipartFile("file", "ref.wav", "audio/wav", AUDIO_BYTES))
                        .with(auth("reference-audio-v2-no-write-" + UUID.randomUUID(),
                                "asset:reference-audio:read")))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete(API_PATH + "/reference-audios/{referenceId}", referenceId).with(actor.caller()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(API_PATH + "/reference-audios/{referenceId}", referenceId).with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("REFERENCE_AUDIO_NOT_FOUND"));
        mockMvc.perform(get(API_PATH + "/reference-audios").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void voiceLibraryListTagsAndFilters() throws Exception {
        TestActor actor = createActor("voice-v2-reader", "asset:voice:read");
        MvcResult list = mockMvc.perform(get(API_PATH + "/voice-library").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(org.hamcrest.Matchers.greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$.items[0].voiceName").value("Warm Female"))
                .andExpect(jsonPath("$.items[0].status").value("ENABLED"))
                .andReturn();
        List<Object> tagsOfFirstVoice = JsonPath.read(
                list.getResponse().getContentAsString(), "$.items[0].tags");
        assertThat(tagsOfFirstVoice).hasSize(3);

        mockMvc.perform(get(API_PATH + "/voice-library")
                        .param("tagType", "TONE")
                        .param("tagCode", "warm")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].voiceCode").value("zh_female_warm"));
        mockMvc.perform(get(API_PATH + "/voice-library").param("gender", "male").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].voiceCode").value("zh_male_calm"));
        mockMvc.perform(get(API_PATH + "/voice-library").param("keyword", "calm").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));

        MvcResult tags = mockMvc.perform(get(API_PATH + "/voice-library/tags").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.characterTypes").isArray())
                .andExpect(jsonPath("$.voiceStyles").isArray())
                .andExpect(jsonPath("$.tones").isArray())
                .andExpect(jsonPath("$.languages").isArray())
                .andReturn();
        List<String> toneCodes = JsonPath.read(
                tags.getResponse().getContentAsString(), "$.tones[*].code");
        assertThat(toneCodes).contains("warm", "calm");
        assertThat((List<String>) JsonPath.read(
                tags.getResponse().getContentAsString(), "$.genders")).contains("female", "male");

        mockMvc.perform(get(API_PATH + "/voice-library")
                        .param("tagType", "UNKNOWN")
                        .with(actor.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_VOICE_TAG_TYPE"));
        mockMvc.perform(get(API_PATH + "/voice-library")
                        .with(auth("voice-v2-none-" + UUID.randomUUID())))
                .andExpect(status().isForbidden());
    }

    @Test
    void styleAnalysisSubmitActiveStatusAndIdempotency() throws Exception {
        TestActor actor = createActor(
                "style-v2-owner", "asset:upload", "asset:style:analyze", "asset:read");
        MvcResult upload = mockMvc.perform(multipart(API_PATH + "/assets/upload")
                        .file(new MockMultipartFile("file", "style.png", "image/png", AUDIO_BYTES))
                        .with(actor.caller()))
                .andExpect(status().isCreated())
                .andReturn();
        String imageUrl = readString(upload, "$.url");

        MvcResult submitted = mockMvc.perform(post(API_PATH + "/asset-style-analysis")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"imageUrl\":\"" + imageUrl + "\",\"requestId\":\"req-1\"}")
                        .with(actor.caller()))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.requestId").value("req-1"))
                .andExpect(jsonPath("$.imageUrl").value(imageUrl))
                .andReturn();
        long analysisId = readLong(submitted, "$.id");

        mockMvc.perform(post(API_PATH + "/asset-style-analysis")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"imageUrl\":\"" + imageUrl + "\",\"requestId\":\"req-1\"}")
                        .with(actor.caller()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value((int) analysisId));
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from rh_asset_style_analysis where owner_user_id = ?",
                Integer.class,
                actor.userId())).isEqualTo(1);

        mockMvc.perform(get(API_PATH + "/asset-style-analysis/active").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.analysis.id").value((int) analysisId));
        mockMvc.perform(get(API_PATH + "/asset-style-analysis/{analysisId}", analysisId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));
        mockMvc.perform(get(API_PATH + "/asset-style-analysis").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(post(API_PATH + "/asset-style-analysis")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"imageUrl\":\"" + imageUrl + "\",\"requestId\":\"req-2\"}")
                        .with(actor.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STYLE_ANALYSIS_IN_PROGRESS"));

        TestActor other = createActor("style-v2-other", "asset:style:analyze");
        mockMvc.perform(get(API_PATH + "/asset-style-analysis/{analysisId}", analysisId).with(other.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("STYLE_ANALYSIS_ACCESS_DENIED"));
        mockMvc.perform(get(API_PATH + "/asset-style-analysis/active")
                        .with(auth("style-v2-none-" + UUID.randomUUID())))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(API_PATH + "/asset-style-analysis")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"imageUrl\":\"x\",\"requestId\":\"bad id!\"}")
                        .with(actor.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mockMvc.perform(get(API_PATH + "/asset-style-analysis/999999").with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("STYLE_ANALYSIS_NOT_FOUND"));
    }

    private TestActor createActor(String prefix, String... permissions) throws Exception {
        String subject = prefix + "-" + UUID.randomUUID();
        RequestPostProcessor caller = auth(subject, permissions);
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        Number userId = JsonPath.read(me.getResponse().getContentAsString(), "$.id");
        return new TestActor(caller, userId.longValue());
    }

    private static long readLong(MvcResult result, String path) throws Exception {
        Number value = JsonPath.read(result.getResponse().getContentAsString(), path);
        return value.longValue();
    }

    private static String readString(MvcResult result, String path) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), path);
    }

    private static Path createStorageRoot() {
        try {
            return Files.createTempDirectory("right-hand-asset-audio-v2-storage-");
        } catch (IOException exception) {
            throw new IllegalStateException("Temporary asset storage directory could not be created.", exception);
        }
    }

    private record TestActor(RequestPostProcessor caller, long userId) {
    }
}
