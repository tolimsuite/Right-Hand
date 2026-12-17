package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AssistantV2ArtifactIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void artifactContentMediaPaginationAndFailures() throws Exception {
        TestActor actor = createActor("v2-artifact", "assistant:read", "assistant:write");
        long sessionId = createSession(actor.caller(), "Artifact session");

        MvcResult created = mockMvc.perform(
                        post(API_PATH + "/assistant/sessions/{sessionId}/artifacts", sessionId)
                                .with(actor.caller())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Storyboard script\",\"kind\":\"script\","
                                        + "\"mimeType\":\"text/markdown\",\"content\":\"# Hello\","
                                        + "\"media\":{\"width\":640,\"height\":480},"
                                        + "\"seriesKey\":\"series-a\",\"episodeIndex\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Storyboard script"))
                .andExpect(jsonPath("$.kind").value("SCRIPT"))
                .andExpect(jsonPath("$.mimeType").value("text/markdown"))
                .andExpect(jsonPath("$.reviewStatus").value("PENDING"))
                .andExpect(jsonPath("$.seriesKey").value("series-a"))
                .andExpect(jsonPath("$.episodeIndex").value(1))
                .andExpect(jsonPath("$.contentHash").isNotEmpty())
                .andReturn();
        String body = created.getResponse().getContentAsString();
        long artifactId = longAt(body, "$.id");
        assertThat(((String) JsonPath.read(body, "$.contentHash"))).hasSize(64);

        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/artifacts", sessionId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) artifactId));

        mockMvc.perform(get(API_PATH + "/assistant/artifacts/{artifactId}", artifactId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) artifactId));
        mockMvc.perform(get(API_PATH + "/assistant/artifacts/{artifactId}/media", artifactId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.artifactId").value((int) artifactId))
                .andExpect(jsonPath("$.mimeType").value("text/markdown"))
                .andExpect(jsonPath("$.media.width").value(640))
                .andExpect(jsonPath("$.media.height").value(480));
        mockMvc.perform(get(API_PATH + "/assistant/artifacts/{artifactId}/content", artifactId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("# Hello"))
                .andExpect(jsonPath("$.contentLength").value(7))
                .andExpect(jsonPath("$.contentHash").isNotEmpty());

        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/artifacts?page=-1", sessionId)
                        .with(actor.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE"));
        mockMvc.perform(get(API_PATH + "/assistant/artifacts/999999999").with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_ARTIFACT_NOT_FOUND"));
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/artifacts", sessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\" \",\"kind\":\"SCRIPT\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        TestActor intruder = createActor("v2-artifact-intruder", "assistant:read");
        mockMvc.perform(get(API_PATH + "/assistant/artifacts/{artifactId}", artifactId)
                        .with(intruder.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SESSION_ACCESS_DENIED"));
    }

    @Test
    void reviewLifecycleUpdatesArtifactStatusAndPaginates() throws Exception {
        TestActor actor = createActor("v2-review", "assistant:read", "assistant:write");
        long sessionId = createSession(actor.caller(), "Review session");
        long artifactId = createArtifact(actor.caller(), sessionId, "Review artifact", "story");

        mockMvc.perform(post(API_PATH + "/assistant/artifacts/{artifactId}/reviews", artifactId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"approved\",\"rating\":5,\"comment\":\"Looks good\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.rating").value(5))
                .andExpect(jsonPath("$.comment").value("Looks good"));

        mockMvc.perform(get(API_PATH + "/assistant/artifacts/{artifactId}", artifactId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewStatus").value("APPROVED"));

        mockMvc.perform(post(API_PATH + "/assistant/artifacts/{artifactId}/reviews", artifactId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"MAYBE\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REVIEW_STATUS"));
        mockMvc.perform(post(API_PATH + "/assistant/artifacts/{artifactId}/reviews", artifactId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\",\"rating\":6}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        mockMvc.perform(post(API_PATH + "/assistant/artifacts/{artifactId}/reviews", artifactId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CHANGES_REQUESTED\",\"comment\":\"Revise ending\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(get(API_PATH + "/assistant/artifacts/{artifactId}/reviews?page=0&size=1", artifactId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].status").value("CHANGES_REQUESTED"));
        mockMvc.perform(get(API_PATH + "/assistant/artifacts/{artifactId}", artifactId).with(actor.caller()))
                .andExpect(jsonPath("$.reviewStatus").value("CHANGES_REQUESTED"));
    }

    @Test
    void sourceCoverageManifestAndContent() throws Exception {
        TestActor actor = createActor("v2-source", "assistant:read", "assistant:write");
        long sessionId = createSession(actor.caller(), "Source session");
        long artifactId = createArtifact(actor.caller(), sessionId, "Sourced artifact", "report");

        MvcResult first = mockMvc.perform(post(API_PATH + "/assistant/artifacts/{artifactId}/sources", artifactId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Interview notes\",\"locator\":\"memory://notes/1\","
                                + "\"content\":\"Primary source text\",\"coverageStatus\":\"covered\","
                                + "\"startOffset\":0,\"endOffset\":20}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coverageStatus").value("COVERED"))
                .andExpect(jsonPath("$.locator").value("memory://notes/1"))
                .andExpect(jsonPath("$.contentHash").isNotEmpty())
                .andReturn();
        long sourceId = longAt(first.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post(API_PATH + "/assistant/artifacts/{artifactId}/sources", artifactId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"locator\":\"memory://notes/2\",\"content\":\"Partial source text\","
                                + "\"coverageStatus\":\"PARTIAL\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get(API_PATH + "/assistant/artifacts/{artifactId}/source-coverage", artifactId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSources").value(2))
                .andExpect(jsonPath("$.coveredSources").value(1))
                .andExpect(jsonPath("$.partialSources").value(1))
                .andExpect(jsonPath("$.uncoveredSources").value(0));

        mockMvc.perform(get(API_PATH + "/assistant/artifacts/{artifactId}/sources?page=0&size=1", artifactId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].id").value((int) sourceId));
        mockMvc.perform(get(API_PATH + "/assistant/artifacts/{artifactId}/source-manifest", artifactId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.artifactId").value((int) artifactId))
                .andExpect(jsonPath("$.sources.length()").value(2))
                .andExpect(jsonPath("$.sources[0].id").value((int) sourceId))
                .andExpect(jsonPath("$.sources[0].contentHash").isNotEmpty());
        mockMvc.perform(get(
                        API_PATH + "/assistant/artifacts/{artifactId}/sources/{sourceId}/content",
                        artifactId,
                        sourceId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("Primary source text"))
                .andExpect(jsonPath("$.id").value((int) sourceId));

        mockMvc.perform(post(API_PATH + "/assistant/artifacts/{artifactId}/sources", artifactId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"locator\":\"memory://bad\",\"content\":\"x\",\"coverageStatus\":\"MAYBE\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_COVERAGE_STATUS"));
        mockMvc.perform(post(API_PATH + "/assistant/artifacts/{artifactId}/sources", artifactId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mockMvc.perform(get(
                        API_PATH + "/assistant/artifacts/{artifactId}/sources/999999999/content",
                        artifactId)
                        .with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_ARTIFACT_SOURCE_NOT_FOUND"));
    }

    @Test
    void adoptionAndSeriesAdoptionLifecycle() throws Exception {
        TestActor actor = createActor("v2-adopt", "assistant:read", "assistant:write");
        long sessionId = createSession(actor.caller(), "Adoption session");
        long firstId = createSeriesArtifact(actor.caller(), sessionId, "Series artifact one", "series-1", 1);
        long secondId = createSeriesArtifact(actor.caller(), sessionId, "Series artifact two", "series-1", 2);
        long standaloneId = createArtifact(actor.caller(), sessionId, "Standalone artifact", "note");

        mockMvc.perform(get(
                        API_PATH + "/assistant/artifacts/{artifactId}/adoption-capabilities", firstId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.adoptable").value(true))
                .andExpect(jsonPath("$.seriesEligible").value(true))
                .andExpect(jsonPath("$.supportedTargetKinds").isArray())
                .andExpect(jsonPath("$.contentHash").isNotEmpty());

        String clientRequestId = "adopt-" + UUID.randomUUID();
        String adoptBody = "{\"targetKind\":\"CANVAS_NODE\",\"targetObjectId\":\"node-1\","
                + "\"clientRequestId\":\"" + clientRequestId + "\"}";
        MvcResult adopted = mockMvc.perform(
                        post(API_PATH + "/assistant/artifacts/{artifactId}/adopt", firstId)
                                .with(actor.caller())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(adoptBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scope").value("ARTIFACT"))
                .andExpect(jsonPath("$.targetKind").value("CANVAS_NODE"))
                .andExpect(jsonPath("$.targetObjectId").value("node-1"))
                .andReturn();
        long adoptionId = longAt(adopted.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post(API_PATH + "/assistant/artifacts/{artifactId}/adopt", firstId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(adoptBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) adoptionId));
        mockMvc.perform(post(API_PATH + "/assistant/artifacts/{artifactId}/adopt", firstId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetKind\":\"CANVAS_NODE\",\"targetObjectId\":\"node-2\","
                                + "\"clientRequestId\":\"" + clientRequestId + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_ADOPTION_IDEMPOTENCY_CONFLICT"));

        mockMvc.perform(get(
                        API_PATH + "/assistant/artifacts/{artifactId}/series-adoption-capabilities", firstId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible").value(true))
                .andExpect(jsonPath("$.seriesKey").value("series-1"))
                .andExpect(jsonPath("$.artifactCount").value(2))
                .andExpect(jsonPath("$.artifactIds.length()").value(2));

        String seriesClientRequestId = "series-adopt-" + UUID.randomUUID();
        String seriesBody = "{\"targetKind\":\"STUDIO_WORK\",\"targetObjectId\":\"work-1\","
                + "\"clientRequestId\":\"" + seriesClientRequestId + "\"}";
        mockMvc.perform(post(API_PATH + "/assistant/artifacts/{artifactId}/series-adopt", firstId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(seriesBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.seriesKey").value("series-1"))
                .andExpect(jsonPath("$.artifactCount").value(2))
                .andExpect(jsonPath("$.adoption.scope").value("SERIES"))
                .andExpect(jsonPath("$.adoption.targetKind").value("STUDIO_WORK"));
        mockMvc.perform(post(API_PATH + "/assistant/artifacts/{artifactId}/series-adopt", firstId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(seriesBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.adoption.clientRequestId").value(seriesClientRequestId));

        mockMvc.perform(get(
                        API_PATH + "/assistant/artifacts/{artifactId}/series-adoption-capabilities", standaloneId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible").value(false))
                .andExpect(jsonPath("$.artifactCount").value(0));
        mockMvc.perform(post(API_PATH + "/assistant/artifacts/{artifactId}/series-adopt", standaloneId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetKind\":\"STUDIO_WORK\",\"targetObjectId\":\"work-1\","
                                + "\"clientRequestId\":\"series-standalone-" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_ARTIFACT_NOT_IN_SERIES"));

        TestActor intruder = createActor("v2-adopt-intruder", "assistant:read", "assistant:write");
        mockMvc.perform(post(API_PATH + "/assistant/artifacts/{artifactId}/adopt", firstId)
                        .with(intruder.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetKind\":\"CANVAS_NODE\",\"targetObjectId\":\"node-3\","
                                + "\"clientRequestId\":\"adopt-intruder-" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isForbidden());

        assertThat(secondId).isPositive();
        assertThat(adoptionId).isPositive();
    }

    private long createArtifact(
            RequestPostProcessor caller, long sessionId, String title, String kind) throws Exception {
        MvcResult result = mockMvc.perform(
                        post(API_PATH + "/assistant/sessions/{sessionId}/artifacts", sessionId)
                                .with(caller)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"" + title + "\",\"kind\":\"" + kind
                                        + "\",\"content\":\"artifact content\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return longAt(result.getResponse().getContentAsString(), "$.id");
    }

    private long createSeriesArtifact(
            RequestPostProcessor caller,
            long sessionId,
            String title,
            String seriesKey,
            int episodeIndex)
            throws Exception {
        MvcResult result = mockMvc.perform(
                        post(API_PATH + "/assistant/sessions/{sessionId}/artifacts", sessionId)
                                .with(caller)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"" + title + "\",\"kind\":\"SCRIPT\","
                                        + "\"content\":\"series content\",\"seriesKey\":\"" + seriesKey
                                        + "\",\"episodeIndex\":" + episodeIndex + "}"))
                .andExpect(status().isOk())
                .andReturn();
        return longAt(result.getResponse().getContentAsString(), "$.id");
    }

    private TestActor createActor(String prefix, String... permissions) throws Exception {
        RequestPostProcessor caller = auth(prefix + "-" + UUID.randomUUID(), permissions);
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        Number userId = JsonPath.read(me.getResponse().getContentAsString(), "$.id");
        return new TestActor(userId.longValue(), caller);
    }

    private long createSession(RequestPostProcessor caller, String title) throws Exception {
        MvcResult result = mockMvc.perform(post(API_PATH + "/assistant/sessions")
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return longAt(result.getResponse().getContentAsString(), "$.id");
    }

    private static long longAt(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }

    private record TestActor(long userId, RequestPostProcessor caller) {
    }
}
