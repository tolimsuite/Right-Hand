package com.righthand.server;

import static com.righthand.server.TestJwt.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.identity.security.BrainIdJwtAuthenticationConverter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StudioPipelineIntegrationTest {
    private static final String WORK_BASE = "/api/v1/studio/works";
    private static final String EPISODE_BASE = "/api/v1/studio/episodes";
    private static final String READ = "studio:read";
    private static final String WRITE = "studio:write";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private BrainIdJwtAuthenticationConverter authenticationConverter;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void studioPermissionsAreSeededAndUserCanUseStudioRoutes() throws Exception {
        List<String> seeded = jdbcTemplate.queryForList(
                "select code from rh_identity_permission where id in (16, 17) order by id", String.class);
        assertThat(seeded).containsExactly(READ, WRITE);
        for (String role : List.of("ADMIN", "USER")) {
            List<String> granted = jdbcTemplate.queryForList(
                    "select p.code from rh_identity_permission p "
                            + "join rh_identity_role_permission rp on rp.permission_id = p.id "
                            + "join rh_identity_role r on r.id = rp.role_id "
                            + "where r.code = ? and p.code in ('studio:read', 'studio:write') order by p.code",
                    String.class,
                    role);
            assertThat(granted).containsExactly(READ, WRITE);
        }

        String subject = "studio-seed-" + uniqueSuffix();
        AbstractAuthenticationToken token = authenticationConverter.convert(tokenFor(subject));
        assertThat(authorityNames(token)).contains(READ, WRITE);
        mockMvc.perform(post(WORK_BASE).with(authentication(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Seeded user work\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(get(WORK_BASE).with(authentication(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].title").value("Seeded user work"));
    }

    @Test
    void studioRoutesRequireAuthenticationAndStudioAuthority() throws Exception {
        mockMvc.perform(get(WORK_BASE))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors").isArray());
        mockMvc.perform(post(WORK_BASE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"No auth\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        String nobody = "studio-nobody-" + uniqueSuffix();
        expectError(get(WORK_BASE).with(auth(nobody)), 403, "FORBIDDEN");
        expectError(post(WORK_BASE).with(auth(nobody))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Forbidden\"}"), 403, "FORBIDDEN");

        String reader = "studio-reader-" + uniqueSuffix();
        mockMvc.perform(get(WORK_BASE).with(auth(reader, READ)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));
        expectError(post(WORK_BASE).with(auth(reader, READ))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Forbidden\"}"), 403, "FORBIDDEN");
        expectError(get(WORK_BASE).with(auth("studio-writer-" + uniqueSuffix(), WRITE)), 403, "FORBIDDEN");
    }

    @Test
    void worksSupportCreateListDetailUpdateAndSoftDelete() throws Exception {
        String subject = "studio-owner-" + uniqueSuffix();
        JwtRequestPostProcessor owner = studioUser(subject);
        String otherSubject = "studio-other-" + uniqueSuffix();
        long otherWorkId = createWork(studioUser(otherSubject), "Other owner work");

        MvcResult created = mockMvc.perform(post(WORK_BASE)
                        .with(owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(workBody(
                                "First work", "First description", "Sci-Fi", "Anime", "16:9",
                                "plot", "auto_grid", null)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.title").value("First work"))
                .andExpect(jsonPath("$.description").value("First description"))
                .andExpect(jsonPath("$.genre").value("Sci-Fi"))
                .andExpect(jsonPath("$.style").value("Anime"))
                .andExpect(jsonPath("$.aspectRatio").value("16:9"))
                .andExpect(jsonPath("$.scriptType").value("plot"))
                .andExpect(jsonPath("$.creationMode").value("auto_grid"))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.currentStep").value("GLOBAL_SETTING"))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.episodes").isArray())
                .andExpect(jsonPath("$.episodes.length()").value(0))
                .andExpect(jsonPath("$.ownerUserId").doesNotExist())
                .andExpect(jsonPath("$.owner").doesNotExist())
                .andExpect(jsonPath("$.data").doesNotExist())
                .andReturn();
        String createdBody = created.getResponse().getContentAsString();
        long workId = readLong(createdBody, "$.id");
        String createdAt = readString(createdBody, "$.createdAt");
        assertThat(created.getResponse().getHeader("Location"))
                .endsWith("/api/v1/studio/works/" + workId);

        mockMvc.perform(get(WORK_BASE).with(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) workId))
                .andExpect(jsonPath("$.items[0].episodes").doesNotExist());
        mockMvc.perform(get(WORK_BASE + "/" + workId).with(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) workId))
                .andExpect(jsonPath("$.title").value("First work"))
                .andExpect(jsonPath("$.episodes").isArray())
                .andExpect(jsonPath("$.episodes.length()").value(0));

        long secondWorkId = createWork(owner, "Second work");
        MvcResult twoWorks = mockMvc.perform(get(WORK_BASE).with(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andReturn();
        List<Integer> twoIds = JsonPath.read(
                twoWorks.getResponse().getContentAsString(), "$.items[*].id");
        assertThat(twoIds).containsExactly((int) secondWorkId, (int) workId);

        MvcResult updated = mockMvc.perform(put(WORK_BASE + "/" + workId)
                        .with(owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(workBody(
                                "Updated work", "Updated description", "Fantasy", "Comic", "9:16",
                                "monologue", "pro", "IN_PROGRESS")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) workId))
                .andExpect(jsonPath("$.title").value("Updated work"))
                .andExpect(jsonPath("$.description").value("Updated description"))
                .andExpect(jsonPath("$.genre").value("Fantasy"))
                .andExpect(jsonPath("$.style").value("Comic"))
                .andExpect(jsonPath("$.aspectRatio").value("9:16"))
                .andExpect(jsonPath("$.scriptType").value("monologue"))
                .andExpect(jsonPath("$.creationMode").value("pro"))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.currentStep").value("GLOBAL_SETTING"))
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.episodes").isArray())
                .andReturn();
        assertThat(readString(updated.getResponse().getContentAsString(), "$.createdAt"))
                .isEqualTo(createdAt);

        MvcResult reordered = mockMvc.perform(get(WORK_BASE).with(owner))
                .andExpect(status().isOk())
                .andReturn();
        List<Integer> reorderedIds = JsonPath.read(
                reordered.getResponse().getContentAsString(), "$.items[*].id");
        assertThat(reorderedIds).containsExactly((int) workId, (int) secondWorkId);

        mockMvc.perform(delete(WORK_BASE + "/" + workId).with(owner))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        mockMvc.perform(delete(WORK_BASE + "/" + workId).with(owner))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(WORK_BASE + "/" + workId).with(owner))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("STUDIO_WORK_NOT_FOUND"));
        mockMvc.perform(get(WORK_BASE).with(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) secondWorkId));
        Integer deletedCount = jdbcTemplate.queryForObject(
                "select count(*) from rh_studio_work where id = ? and deleted_at is not null",
                Integer.class,
                workId);
        assertThat(deletedCount).isEqualTo(1);
        mockMvc.perform(get(WORK_BASE + "/" + otherWorkId).with(studioUser(otherSubject)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Other owner work"));
    }

    @Test
    void ownerIsolationAndAdminOverrideAreEnforced() throws Exception {
        JwtRequestPostProcessor owner = studioUser("studio-owner-" + uniqueSuffix());
        JwtRequestPostProcessor intruder = studioUser("studio-intruder-" + uniqueSuffix());
        long workId = createWork(owner, "Private work");
        long episodeId = createEpisode(owner, workId, "{\"title\":\"Episode one\"}");
        saveStage(owner, episodeId, "GLOBAL_SETTING", "\"draft\"");

        expectError(get(WORK_BASE + "/" + workId).with(intruder), 403, "STUDIO_WORK_ACCESS_DENIED");
        expectError(put(WORK_BASE + "/" + workId).with(intruder)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Stolen\"}"), 403, "STUDIO_WORK_ACCESS_DENIED");
        expectError(delete(WORK_BASE + "/" + workId).with(intruder), 403, "STUDIO_WORK_ACCESS_DENIED");
        expectError(post(WORK_BASE + "/" + workId + "/episodes").with(intruder)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Stolen episode\"}"), 403, "STUDIO_WORK_ACCESS_DENIED");
        expectError(get(WORK_BASE + "/" + workId + "/episodes").with(intruder),
                403, "STUDIO_WORK_ACCESS_DENIED");
        expectError(get(EPISODE_BASE + "/" + episodeId).with(intruder),
                403, "STUDIO_EPISODE_ACCESS_DENIED");
        expectError(get(EPISODE_BASE + "/" + episodeId + "/stages/GLOBAL_SETTING").with(intruder),
                403, "STUDIO_EPISODE_ACCESS_DENIED");
        expectError(put(EPISODE_BASE + "/" + episodeId + "/stages/GLOBAL_SETTING").with(intruder)
                .contentType(MediaType.APPLICATION_JSON)
                .content(saveStageBody("\"stolen\"", null)), 403, "STUDIO_EPISODE_ACCESS_DENIED");
        expectError(post(EPISODE_BASE + "/" + episodeId + "/advance").with(intruder)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"stage\":\"PREVIEW\"}"), 403, "STUDIO_EPISODE_ACCESS_DENIED");

        mockMvc.perform(get(WORK_BASE + "/" + workId).with(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Private work"));
        mockMvc.perform(get(EPISODE_BASE + "/" + episodeId + "/stages/GLOBAL_SETTING").with(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(1))
                .andExpect(jsonPath("$.contentJson").value("\"draft\""));

        expectError(get(WORK_BASE + "/999999999").with(owner), 404, "STUDIO_WORK_NOT_FOUND");
        expectError(get(EPISODE_BASE + "/999999999").with(owner), 404, "STUDIO_EPISODE_NOT_FOUND");
        expectError(get(EPISODE_BASE + "/" + episodeId + "/stages/STORY_SCRIPT").with(owner),
                404, "STUDIO_STAGE_NOT_FOUND");

        JwtRequestPostProcessor admin = auth("admin-subject", READ, WRITE);
        mockMvc.perform(get(WORK_BASE + "/" + workId).with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Private work"));
        mockMvc.perform(get(EPISODE_BASE + "/" + episodeId).with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) episodeId));
        mockMvc.perform(put(WORK_BASE + "/" + workId).with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Admin updated\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Admin updated"));
        MvcResult adminEpisode = mockMvc.perform(post(WORK_BASE + "/" + workId + "/episodes").with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Admin episode\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long adminEpisodeId = readLong(adminEpisode.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(get(EPISODE_BASE + "/" + adminEpisodeId).with(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Admin episode"))
                .andExpect(jsonPath("$.episodeNo").value(2));
        long adminWorkId = createWork(admin, "Admin own work");
        MvcResult adminList = mockMvc.perform(get(WORK_BASE).with(admin))
                .andExpect(status().isOk())
                .andReturn();
        List<Integer> adminWorkIds = JsonPath.read(
                adminList.getResponse().getContentAsString(), "$.items[*].id");
        assertThat(adminWorkIds).contains((int) adminWorkId).doesNotContain((int) workId);
    }

    @Test
    void episodesUseAutoNumberingRejectDuplicatesAndPaginate() throws Exception {
        JwtRequestPostProcessor owner = studioUser("studio-episodes-" + uniqueSuffix());
        long workId = createWork(owner, "Series");
        String episodesUrl = WORK_BASE + "/" + workId + "/episodes";

        MvcResult first = mockMvc.perform(post(episodesUrl).with(owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Episode 1\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.workId").value((int) workId))
                .andExpect(jsonPath("$.episodeNo").value(1))
                .andExpect(jsonPath("$.title").value("Episode 1"))
                .andExpect(jsonPath("$.currentStep").value("GLOBAL_SETTING"))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.stages").isArray())
                .andExpect(jsonPath("$.stages.length()").value(0))
                .andExpect(jsonPath("$.ownerUserId").doesNotExist())
                .andReturn();
        long firstEpisodeId = readLong(first.getResponse().getContentAsString(), "$.id");
        assertThat(first.getResponse().getHeader("Location"))
                .endsWith("/api/v1/studio/episodes/" + firstEpisodeId);

        long secondEpisodeId = createEpisode(owner, workId, "{\"title\":\"Episode 2\"}");
        long fifthEpisodeId = createEpisode(
                owner, workId, "{\"title\":\"Episode 5\",\"episodeNo\":5}");
        long sixthEpisodeId = createEpisode(owner, workId, "{\"title\":\"Episode 6\"}");

        mockMvc.perform(post(episodesUrl).with(owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Duplicate\",\"episodeNo\":5}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STUDIO_EPISODE_NO_CONFLICT"));
        mockMvc.perform(post(episodesUrl).with(owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("title"));
        mockMvc.perform(post(episodesUrl).with(owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Bad number\",\"episodeNo\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("episodeNo"));

        mockMvc.perform(get(WORK_BASE + "/" + workId).with(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.episodes.length()").value(4))
                .andExpect(jsonPath("$.episodes[0].episodeNo").value(1))
                .andExpect(jsonPath("$.episodes[1].episodeNo").value(2))
                .andExpect(jsonPath("$.episodes[2].episodeNo").value(5))
                .andExpect(jsonPath("$.episodes[3].episodeNo").value(6))
                .andExpect(jsonPath("$.episodes[3].id").value((int) sixthEpisodeId));

        mockMvc.perform(get(episodesUrl).with(owner).param("page", "0").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.total").value(4))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].id").value((int) firstEpisodeId))
                .andExpect(jsonPath("$.items[1].id").value((int) secondEpisodeId));
        mockMvc.perform(get(episodesUrl).with(owner).param("page", "1").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) fifthEpisodeId))
                .andExpect(jsonPath("$.items[1].id").value((int) sixthEpisodeId));
        expectError(get(episodesUrl).with(owner).param("page", "-1"), 400, "INVALID_PAGE");
        expectError(get(episodesUrl).with(owner).param("size", "0"), 400, "INVALID_PAGE_SIZE");
        expectError(get(episodesUrl).with(owner).param("size", "101"), 400, "INVALID_PAGE_SIZE");

        mockMvc.perform(get(EPISODE_BASE + "/" + firstEpisodeId).with(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) firstEpisodeId))
                .andExpect(jsonPath("$.workId").value((int) workId))
                .andExpect(jsonPath("$.episodeNo").value(1))
                .andExpect(jsonPath("$.currentStep").value("GLOBAL_SETTING"))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.stages").isArray())
                .andExpect(jsonPath("$.stages.length()").value(0));
    }

    @Test
    void stageDocumentsValidateJsonTrackRevisionsAndSummarize() throws Exception {
        JwtRequestPostProcessor owner = studioUser("studio-stage-" + uniqueSuffix());
        long workId = createWork(owner, "Stage work");
        long episodeId = createEpisode(owner, workId, "{\"title\":\"Episode\"}");
        String stageUrl = EPISODE_BASE + "/" + episodeId + "/stages/";

        expectError(get(stageUrl + "GLOBAL_SETTING").with(owner), 404, "STUDIO_STAGE_NOT_FOUND");
        expectError(get(stageUrl + "UNKNOWN_STAGE").with(owner), 400, "INVALID_STUDIO_STAGE");
        expectError(put(stageUrl + "UNKNOWN_STAGE").with(owner)
                .contentType(MediaType.APPLICATION_JSON)
                .content(saveStageBody("{}", null)), 400, "INVALID_STUDIO_STAGE");
        expectError(put(stageUrl + "GLOBAL_SETTING").with(owner)
                .contentType(MediaType.APPLICATION_JSON)
                .content(saveStageBody("{\"k\":1}", 7L)), 409, "STUDIO_STAGE_REVISION_CONFLICT");

        String firstContent = "{\"setting\":\"night city\",\"tone\":\"noir\"}";
        mockMvc.perform(put(stageUrl + "GLOBAL_SETTING").with(owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(saveStageBody(firstContent, 1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stage").value("GLOBAL_SETTING"))
                .andExpect(jsonPath("$.contentJson").value(firstContent))
                .andExpect(jsonPath("$.revision").value(1))
                .andExpect(jsonPath("$.updatedAt").isNotEmpty());
        mockMvc.perform(get(stageUrl + "GLOBAL_SETTING").with(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stage").value("GLOBAL_SETTING"))
                .andExpect(jsonPath("$.contentJson").value(firstContent))
                .andExpect(jsonPath("$.revision").value(1));
        mockMvc.perform(get(EPISODE_BASE + "/" + episodeId).with(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.stages.length()").value(1))
                .andExpect(jsonPath("$.stages[0].stage").value("GLOBAL_SETTING"))
                .andExpect(jsonPath("$.stages[0].revision").value(1))
                .andExpect(jsonPath("$.stages[0].contentJson").doesNotExist())
                .andExpect(jsonPath("$.stages[0].updatedAt").isNotEmpty());
        mockMvc.perform(get(WORK_BASE + "/" + workId).with(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(3))
                .andExpect(jsonPath("$.episodes[0].version").value(2));

        String secondContent = "[1, 2, {\"ok\": true}]";
        mockMvc.perform(put(stageUrl + "GLOBAL_SETTING").with(owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(saveStageBody(secondContent, null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contentJson").value(secondContent))
                .andExpect(jsonPath("$.revision").value(2));
        expectError(put(stageUrl + "GLOBAL_SETTING").with(owner)
                .contentType(MediaType.APPLICATION_JSON)
                .content(saveStageBody("{\"stale\":true}", 1L)), 409, "STUDIO_STAGE_REVISION_CONFLICT");
        mockMvc.perform(get(stageUrl + "GLOBAL_SETTING").with(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contentJson").value(secondContent))
                .andExpect(jsonPath("$.revision").value(2));

        String thirdContent = "\"scalar\"";
        mockMvc.perform(put(stageUrl + "GLOBAL_SETTING").with(owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(saveStageBody(thirdContent, 2L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contentJson").value(thirdContent))
                .andExpect(jsonPath("$.revision").value(3));

        Map<String, String> otherStages = new LinkedHashMap<>();
        otherStages.put("STORY_SCRIPT", "null");
        otherStages.put("SCENE_CHARACTER", "true");
        otherStages.put("STORYBOARD_SCRIPT", "42");
        otherStages.put("STORYBOARD_VIDEO", "\"text value\"");
        otherStages.put("DUBBING", "[1, 2, 3]");
        otherStages.put("PREVIEW", "{\"ready\": true}");
        for (Map.Entry<String, String> entry : otherStages.entrySet()) {
            mockMvc.perform(put(stageUrl + entry.getKey()).with(owner)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(saveStageBody(entry.getValue(), null)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.stage").value(entry.getKey()))
                    .andExpect(jsonPath("$.contentJson").value(entry.getValue()))
                    .andExpect(jsonPath("$.revision").value(1));
        }
        mockMvc.perform(get(EPISODE_BASE + "/" + episodeId).with(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stages.length()").value(7))
                .andExpect(jsonPath("$.stages[0].stage").value("GLOBAL_SETTING"))
                .andExpect(jsonPath("$.stages[0].revision").value(3))
                .andExpect(jsonPath("$.stages[1].stage").value("STORY_SCRIPT"))
                .andExpect(jsonPath("$.stages[2].stage").value("SCENE_CHARACTER"))
                .andExpect(jsonPath("$.stages[3].stage").value("STORYBOARD_SCRIPT"))
                .andExpect(jsonPath("$.stages[4].stage").value("STORYBOARD_VIDEO"))
                .andExpect(jsonPath("$.stages[5].stage").value("DUBBING"))
                .andExpect(jsonPath("$.stages[6].stage").value("PREVIEW"))
                .andExpect(jsonPath("$.stages[6].revision").value(1));

        for (String invalid : List.of("{bad", "", "1 2", "\"unterminated")) {
            expectError(put(stageUrl + "GLOBAL_SETTING").with(owner)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(saveStageBody(invalid, null)), 400, "INVALID_STAGE_CONTENT");
        }
        String oversized = "\"" + "a".repeat(1_048_576) + "\"";
        expectError(put(stageUrl + "GLOBAL_SETTING").with(owner)
                .contentType(MediaType.APPLICATION_JSON)
                .content(saveStageBody(oversized, null)), 400, "INVALID_STAGE_CONTENT");
        mockMvc.perform(get(stageUrl + "GLOBAL_SETTING").with(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contentJson").value(thirdContent))
                .andExpect(jsonPath("$.revision").value(3));
    }

    @Test
    void advanceUpdatesCurrentStepStatusAndVersions() throws Exception {
        JwtRequestPostProcessor owner = studioUser("studio-advance-" + uniqueSuffix());
        long workId = createWork(owner, "Advance work");
        long episodeId = createEpisode(owner, workId, "{\"title\":\"Episode\"}");
        String advanceUrl = EPISODE_BASE + "/" + episodeId + "/advance";

        mockMvc.perform(post(advanceUrl).with(owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stage\":\"STORY_SCRIPT\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) episodeId))
                .andExpect(jsonPath("$.currentStep").value("STORY_SCRIPT"))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.stages").isArray());
        mockMvc.perform(get(WORK_BASE + "/" + workId).with(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentStep").value("STORY_SCRIPT"))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.version").value(3));
        mockMvc.perform(post(advanceUrl).with(owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stage\":\"STORYBOARD_VIDEO\",\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentStep").value("STORYBOARD_VIDEO"))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.version").value(3));
        mockMvc.perform(get(WORK_BASE + "/" + workId).with(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentStep").value("STORYBOARD_VIDEO"))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.version").value(4));
        mockMvc.perform(post(advanceUrl).with(owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stage\":\"PREVIEW\",\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentStep").value("PREVIEW"))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.version").value(4));
        mockMvc.perform(get(WORK_BASE + "/" + workId).with(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentStep").value("PREVIEW"))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.version").value(5));

        expectError(post(advanceUrl).with(owner)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"stage\":\"FINISHED\"}"), 400, "INVALID_STUDIO_STAGE");
        expectError(post(advanceUrl).with(owner)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"stage\":\"PREVIEW\",\"status\":\"DONE\"}"),
                400, "INVALID_STUDIO_STATUS");
        expectError(post(advanceUrl).with(owner)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"), 400, "INVALID_STUDIO_STAGE");
        expectError(post(advanceUrl).with(owner)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"stage\":\"\"}"), 400, "INVALID_STUDIO_STAGE");
        mockMvc.perform(get(EPISODE_BASE + "/" + episodeId).with(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentStep").value("PREVIEW"))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.version").value(4));

        long walkEpisodeId = createEpisode(owner, workId, "{\"title\":\"Stage walk\"}");
        for (String stage : List.of(
                "GLOBAL_SETTING", "STORY_SCRIPT", "SCENE_CHARACTER", "STORYBOARD_SCRIPT",
                "STORYBOARD_VIDEO", "DUBBING", "PREVIEW")) {
            mockMvc.perform(post(EPISODE_BASE + "/" + walkEpisodeId + "/advance").with(owner)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"stage\":\"" + stage + "\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.currentStep").value(stage));
        }
    }

    @Test
    void workValidationAndPaginationUseSharedErrors() throws Exception {
        JwtRequestPostProcessor owner = studioUser("studio-validation-" + uniqueSuffix());
        mockMvc.perform(get(WORK_BASE).with(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.total").value(0));
        expectError(get(WORK_BASE).with(owner).param("page", "-1"), 400, "INVALID_PAGE");
        expectError(get(WORK_BASE).with(owner).param("size", "0"), 400, "INVALID_PAGE_SIZE");
        expectError(get(WORK_BASE).with(owner).param("size", "101"), 400, "INVALID_PAGE_SIZE");

        for (String invalidTitle : List.of("", "   ", "x".repeat(201))) {
            mockMvc.perform(post(WORK_BASE).with(owner)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("title", invalidTitle))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("title"));
        }
        mockMvc.perform(post(WORK_BASE).with(owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(workBody("Valid", null, "g".repeat(65), null, null, null, null, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("genre"));
        mockMvc.perform(post(WORK_BASE).with(owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\": "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

        long firstWorkId = createWork(owner, "One");
        createWork(owner, "Two");
        createWork(owner, "Three");
        mockMvc.perform(get(WORK_BASE).with(owner).param("page", "0").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(2));
        mockMvc.perform(get(WORK_BASE).with(owner).param("page", "1").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.items.length()").value(1));
        mockMvc.perform(get(WORK_BASE).with(owner).param("page", "5").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));
        expectError(put(WORK_BASE + "/" + firstWorkId).with(owner)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"One\",\"status\":\"ARCHIVED\"}"),
                400, "INVALID_STUDIO_STATUS");
        expectError(put(WORK_BASE + "/999999999").with(owner)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Ghost\"}"), 404, "STUDIO_WORK_NOT_FOUND");
        expectError(get(WORK_BASE + "/999999999/episodes").with(owner), 404, "STUDIO_WORK_NOT_FOUND");
    }

    private static JwtRequestPostProcessor studioUser(String subject) {
        return auth(subject, READ, WRITE);
    }

    private String workBody(
            String title,
            String description,
            String genre,
            String style,
            String aspectRatio,
            String scriptType,
            String creationMode,
            String status) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        body.put("description", description);
        body.put("genre", genre);
        body.put("style", style);
        body.put("aspectRatio", aspectRatio);
        body.put("scriptType", scriptType);
        body.put("creationMode", creationMode);
        if (status != null) {
            body.put("status", status);
        }
        return objectMapper.writeValueAsString(body);
    }

    private String saveStageBody(String contentJson, Long expectedRevision) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("contentJson", contentJson);
        if (expectedRevision != null) {
            body.put("expectedRevision", expectedRevision);
        }
        return objectMapper.writeValueAsString(body);
    }

    private long createWork(JwtRequestPostProcessor caller, String title) throws Exception {
        MvcResult result = mockMvc.perform(post(WORK_BASE)
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("title", title))))
                .andExpect(status().isCreated())
                .andReturn();
        return readLong(result.getResponse().getContentAsString(), "$.id");
    }

    private long createEpisode(JwtRequestPostProcessor caller, long workId, String body) throws Exception {
        MvcResult result = mockMvc.perform(post(WORK_BASE + "/" + workId + "/episodes")
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return readLong(result.getResponse().getContentAsString(), "$.id");
    }

    private void saveStage(
            JwtRequestPostProcessor caller, long episodeId, String stage, String contentJson)
            throws Exception {
        mockMvc.perform(put(EPISODE_BASE + "/" + episodeId + "/stages/" + stage)
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(saveStageBody(contentJson, null)))
                .andExpect(status().isOk());
    }

    private void expectError(
            MockHttpServletRequestBuilder request, int expectedStatus, String expectedCode)
            throws Exception {
        mockMvc.perform(request)
                .andExpect(status().is(expectedStatus))
                .andExpect(jsonPath("$.code").value(expectedCode))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors").isArray());
    }

    private static String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private static long readLong(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }

    private static String readString(String body, String path) {
        return JsonPath.read(body, path);
    }

    private static Jwt tokenFor(String subject) {
        return Jwt.withTokenValue("studio-test-token")
                .header("alg", "none")
                .issuer(TestJwt.ISSUER)
                .subject(subject)
                .claim("preferred_username", subject)
                .build();
    }

    private static List<String> authorityNames(AbstractAuthenticationToken token) {
        return token.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();
    }
}
