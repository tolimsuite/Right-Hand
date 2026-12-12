package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.media.SubjectProfile;
import cn.tolim.righthand.domain.media.SubjectProfileRepository;
import cn.tolim.righthand.plugin.profile.SubjectProfileService;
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

class SubjectProfileControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final Pattern LOCATION_PATTERN = Pattern.compile("^/apis/right-hand.tolim.cn/v1/subjects/([0-9a-f-]{36})$");

    private final SubjectProfileRepository subjects = mock(SubjectProfileRepository.class);
    private final AssetRepository assets = mock(AssetRepository.class);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new SubjectProfileController(new SubjectProfileService(subjects, assets,
                    Clock.fixed(NOW, ZoneOffset.UTC))))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void createReturns201WithLocationAndOrderedReferences() throws Exception {
        Id first = givenAsset();
        Id second = givenAsset();

        MvcResult result = mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/subjects")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"name":"Hero","description":"A recurring hero","assetIds":["%s","%s"]}
                                """.formatted(second.value(), first.value())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Hero"))
                .andExpect(jsonPath("$.description").value("A recurring hero"))
                .andExpect(jsonPath("$.assetIds.length()").value(2))
                .andExpect(jsonPath("$.assetIds[0]").value(second.value()))
                .andExpect(jsonPath("$.assetIds[1]").value(first.value()))
                .andExpect(jsonPath("$.createdAt").value(NOW.toString()))
                .andReturn();

        String body = result.getResponse().getContentAsString();
        String location = result.getResponse().getHeader(HttpHeaders.LOCATION);
        assertTrue(LOCATION_PATTERN.matcher(location).matches());
        assertEquals("/apis/right-hand.tolim.cn/v1/subjects/" + JsonPath.read(body, "$.subjectProfileId"), location);
        verify(subjects).save(any(SubjectProfile.class));
    }

    @Test
    void createAcceptsNoReferences() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/subjects")
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"Hero\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.description").isEmpty())
                .andExpect(jsonPath("$.assetIds.length()").value(0));
    }

    @Test
    void createRejectsAnUnknownReferenceAsset() throws Exception {
        when(assets.findById(any(Id.class))).thenReturn(Optional.empty());

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/subjects")
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"Hero\",\"assetIds\":[\"%s\"]}".formatted(Id.generate().value())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1008"));
    }

    @Test
    void createRejectsDuplicateReferences() throws Exception {
        Id assetId = givenAsset();

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/subjects")
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"Hero\",\"assetIds\":[\"%s\",\"%s\"]}"
                                .formatted(assetId.value(), assetId.value())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void createRejectsAMissingName() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/subjects")
                        .contentType(APPLICATION_JSON)
                        .content("{\"description\":\"A recurring hero\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void createRejectsAnOverlongDescription() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/subjects")
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"Hero\",\"description\":\"%s\"}".formatted("d".repeat(2001))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void listReturnsTheRequestedPageWithMetadata() throws Exception {
        SubjectProfile first = profile("First");
        SubjectProfile second = profile("Second");
        when(subjects.findAll(3, 0)).thenReturn(List.of(first, second));
        when(subjects.count()).thenReturn(2L);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/subjects").param("size", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[1].name").value("Second"))
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(3))
                .andExpect(jsonPath("$.hasNext").value(false));
    }

    @Test
    void findReturnsTheStoredProfile() throws Exception {
        SubjectProfile profile = profile("Hero");
        when(subjects.findById(profile.subjectProfileId())).thenReturn(Optional.of(profile));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/subjects/{subjectProfileId}", profile.subjectProfileId().value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subjectProfileId").value(profile.subjectProfileId().value()))
                .andExpect(jsonPath("$.name").value("Hero"));
    }

    @Test
    void findRejectsAnUnknownProfile() throws Exception {
        when(subjects.findById(any(Id.class))).thenReturn(Optional.empty());

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/subjects/{subjectProfileId}", Id.generate().value()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1008"));
    }

    @Test
    void deleteReturns204() throws Exception {
        Id subjectProfileId = Id.generate();
        when(subjects.delete(subjectProfileId)).thenReturn(true);

        mockMvc.perform(delete("/apis/right-hand.tolim.cn/v1/subjects/{subjectProfileId}", subjectProfileId.value()))
                .andExpect(status().isNoContent());
    }

    @Test
    void deleteRejectsAnUnknownProfile() throws Exception {
        when(subjects.delete(any(Id.class))).thenReturn(false);

        mockMvc.perform(delete("/apis/right-hand.tolim.cn/v1/subjects/{subjectProfileId}", Id.generate().value()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1008"));
    }

    private Id givenAsset() {
        MediaAsset asset = new MediaAsset(Id.generate(), null, null, "memory://assets/" + Id.generate().value(),
                "image/png", 10L, 1, 1, null, null, NOW);
        when(assets.findById(asset.assetId())).thenReturn(Optional.of(asset));
        return asset.assetId();
    }

    private static SubjectProfile profile(String name) {
        return new SubjectProfile(Id.generate(), name, null, List.of(), NOW);
    }
}
