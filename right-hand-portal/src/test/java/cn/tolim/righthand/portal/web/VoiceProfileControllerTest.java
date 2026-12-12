package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.media.VoiceProfile;
import cn.tolim.righthand.domain.media.VoiceProfileRepository;
import cn.tolim.righthand.domain.media.VoiceProfileStatus;
import cn.tolim.righthand.plugin.profile.VoiceProfileService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;

class VoiceProfileControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final Pattern LOCATION_PATTERN = Pattern.compile("^/apis/right-hand.tolim.cn/v1/voice-profiles/([0-9a-f-]{36})$");

    private final VoiceProfileRepository voiceProfiles = mock(VoiceProfileRepository.class);
    private final AssetRepository assets = mock(AssetRepository.class);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new VoiceProfileController(new VoiceProfileService(voiceProfiles, assets,
                    Clock.fixed(NOW, ZoneOffset.UTC))))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void createReturns201WithLocationAndReadyByDefault() throws Exception {
        MvcResult result = mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/voice-profiles")
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"Narrator\",\"provider\":\"openai\",\"model\":\"tts-1\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Narrator"))
                .andExpect(jsonPath("$.provider").value("openai"))
                .andExpect(jsonPath("$.model").value("tts-1"))
                .andExpect(jsonPath("$.status").value("READY"))
                .andExpect(jsonPath("$.sampleAssetId").isEmpty())
                .andExpect(jsonPath("$.createdAt").value(NOW.toString()))
                .andReturn();

        String body = result.getResponse().getContentAsString();
        String location = result.getResponse().getHeader(HttpHeaders.LOCATION);
        assertTrue(LOCATION_PATTERN.matcher(location).matches());
        assertEquals("/apis/right-hand.tolim.cn/v1/voice-profiles/" + JsonPath.read(body, "$.voiceProfileId"), location);
        verify(voiceProfiles).save(any(VoiceProfile.class));
    }

    @Test
    void createStoresAKnownSampleAssetAndExplicitStatus() throws Exception {
        MediaAsset sample = sampleAsset();
        when(assets.findById(sample.assetId())).thenReturn(Optional.of(sample));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/voice-profiles")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"name":"Narrator","provider":"openai","model":"tts-1",
                                 "sampleAssetId":"%s","status":"DISABLED"}
                                """.formatted(sample.assetId().value())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sampleAssetId").value(sample.assetId().value()))
                .andExpect(jsonPath("$.status").value("DISABLED"));
    }

    @Test
    void createRejectsAnUnknownSampleAsset() throws Exception {
        when(assets.findById(any(Id.class))).thenReturn(Optional.empty());

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/voice-profiles")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"name":"Narrator","provider":"openai","model":"tts-1",
                                 "sampleAssetId":"%s"}
                                """.formatted(Id.generate().value())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1008"));
    }

    @Test
    void createRejectsAMissingName() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/voice-profiles")
                        .contentType(APPLICATION_JSON)
                        .content("{\"provider\":\"openai\",\"model\":\"tts-1\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void createRejectsAnUnknownStatus() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/voice-profiles")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"name":"Narrator","provider":"openai","model":"tts-1","status":"ready"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1002"));
    }

    @Test
    void listReturnsTheRequestedPageWithMetadata() throws Exception {
        VoiceProfile first = profile("First");
        VoiceProfile second = profile("Second");
        when(voiceProfiles.findAll(2, 2)).thenReturn(List.of(first, second));
        when(voiceProfiles.count()).thenReturn(5L);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/voice-profiles").param("page", "1").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].name").value("First"))
                .andExpect(jsonPath("$.total").value(5))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.hasNext").value(true));

        verify(voiceProfiles).findAll(2, 2);
    }

    @Test
    void listRejectsANonNumericPage() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/voice-profiles").param("page", "first"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void findReturnsTheStoredProfile() throws Exception {
        VoiceProfile profile = profile("Narrator");
        when(voiceProfiles.findById(profile.voiceProfileId())).thenReturn(Optional.of(profile));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/voice-profiles/{voiceProfileId}", profile.voiceProfileId().value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.voiceProfileId").value(profile.voiceProfileId().value()))
                .andExpect(jsonPath("$.name").value("Narrator"))
                .andExpect(jsonPath("$.status").value("READY"));
    }

    @Test
    void findRejectsAnUnknownProfile() throws Exception {
        when(voiceProfiles.findById(any(Id.class))).thenReturn(Optional.empty());

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/voice-profiles/{voiceProfileId}", Id.generate().value()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1008"));
    }

    @Test
    void findRejectsAMalformedId() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/voice-profiles/{voiceProfileId}", "not-an-id"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void deleteReturns204() throws Exception {
        Id voiceProfileId = Id.generate();
        when(voiceProfiles.delete(voiceProfileId)).thenReturn(true);

        mockMvc.perform(delete("/apis/right-hand.tolim.cn/v1/voice-profiles/{voiceProfileId}", voiceProfileId.value()))
                .andExpect(status().isNoContent());
    }

    @Test
    void deleteRejectsAnUnknownProfile() throws Exception {
        when(voiceProfiles.delete(any(Id.class))).thenReturn(false);

        mockMvc.perform(delete("/apis/right-hand.tolim.cn/v1/voice-profiles/{voiceProfileId}", Id.generate().value()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1008"));
    }

    private static VoiceProfile profile(String name) {
        return new VoiceProfile(Id.generate(), name, "openai", "tts-1", null, VoiceProfileStatus.READY, NOW);
    }

    private static MediaAsset sampleAsset() {
        return new MediaAsset(Id.generate(), null, null, "memory://assets/sample.wav", "audio/wav", 10L,
                null, null, 1000L, null, NOW);
    }
}
