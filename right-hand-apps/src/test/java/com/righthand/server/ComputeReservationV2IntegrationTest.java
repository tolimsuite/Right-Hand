package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ComputeReservationV2IntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void reservationLifecycleEnforcesQuotaAndPromotesQueueOrder() throws Exception {
        TestActor actor = createActor("compute-reservation-flow", "compute:read", "compute:manage");
        String shortId = UUID.randomUUID().toString().substring(0, 8);
        String pool = "pool-res-" + shortId;
        long nodeId = createReadyNode(actor, pool, 1);
        String projectKey = "project-" + shortId;

        MvcResult first = mockMvc.perform(post(API_PATH + "/compute/reservations")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reservationJson("res-" + shortId + "-1", "task-" + shortId + "-1", projectKey, pool, 4000, 8000, 16000)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.state").value("RESERVED"))
                .andExpect(jsonPath("$.nodeId").value((int) nodeId))
                .andExpect(jsonPath("$.queuePosition").doesNotExist())
                .andReturn();
        long firstId = readLong(first.getResponse().getContentAsString(), "$.id");
        assertThat(first.getResponse().getHeader("Location"))
                .endsWith(API_PATH + "/compute/reservations/" + firstId);

        MvcResult second = mockMvc.perform(post(API_PATH + "/compute/reservations")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reservationJson("res-" + shortId + "-2", "task-" + shortId + "-2", projectKey, pool, 4000, 8000, 16000)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.state").value("PENDING"))
                .andExpect(jsonPath("$.nodeId").doesNotExist())
                .andExpect(jsonPath("$.queuePosition").value(1))
                .andReturn();
        long secondId = readLong(second.getResponse().getContentAsString(), "$.id");
        MvcResult third = mockMvc.perform(post(API_PATH + "/compute/reservations")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reservationJson("res-" + shortId + "-3", "task-" + shortId + "-3", projectKey, pool, 4000, 8000, 16000)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.state").value("PENDING"))
                .andExpect(jsonPath("$.queuePosition").value(2))
                .andReturn();
        long thirdId = readLong(third.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(get(API_PATH + "/compute/queue").with(actor.caller()).param("poolCode", pool))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].reservationId").value((int) secondId))
                .andExpect(jsonPath("$.items[0].position").value(1))
                .andExpect(jsonPath("$.items[1].position").value(2))
                .andExpect(jsonPath("$.items[1].requestKey").value("res-" + shortId + "-3"));
        mockMvc.perform(get(API_PATH + "/compute/reservations")
                        .with(actor.caller())
                        .param("poolCode", pool)
                        .param("state", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));
        mockMvc.perform(get(API_PATH + "/compute/reservations/{reservationId}", secondId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.queuePosition").value(1));

        mockMvc.perform(post(API_PATH + "/compute/reservations/{reservationId}/complete", firstId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("COMPLETED"))
                .andExpect(jsonPath("$.completedAt").isNotEmpty());
        mockMvc.perform(get(API_PATH + "/compute/reservations/{reservationId}", secondId).with(actor.caller()))
                .andExpect(jsonPath("$.state").value("RESERVED"))
                .andExpect(jsonPath("$.nodeId").value((int) nodeId));
        mockMvc.perform(get(API_PATH + "/compute/reservations/{reservationId}", thirdId).with(actor.caller()))
                .andExpect(jsonPath("$.state").value("PENDING"))
                .andExpect(jsonPath("$.queuePosition").value(1));

        mockMvc.perform(post(API_PATH + "/compute/reservations/{reservationId}/cancel", secondId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledAt").isNotEmpty());
        mockMvc.perform(get(API_PATH + "/compute/reservations/{reservationId}", thirdId).with(actor.caller()))
                .andExpect(jsonPath("$.state").value("RESERVED"))
                .andExpect(jsonPath("$.nodeId").value((int) nodeId));
        mockMvc.perform(post(API_PATH + "/compute/reservations/{reservationId}/complete", thirdId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("COMPLETED"));
        mockMvc.perform(post(API_PATH + "/compute/reservations/{reservationId}/complete", thirdId).with(actor.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMPUTE_RESERVATION_STATE_CONFLICT"));
        mockMvc.perform(get(API_PATH + "/compute/queue").with(actor.caller()).param("poolCode", pool))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void reservationCreationIsIdempotentAndValidatesQuotaAndPermissions() throws Exception {
        TestActor actor = createActor("compute-reservation-quota", "compute:read", "compute:manage");
        TestActor reader = createActor("compute-reservation-reader", "compute:read");
        String shortId = UUID.randomUUID().toString().substring(0, 8);
        String pool = "pool-res-quota-" + shortId;
        long nodeId = createReadyNode(actor, pool, 2);
        String requestKey = "res-quota-" + shortId;
        String body = reservationJson(requestKey, "task-quota-" + shortId, "project-quota-" + shortId, pool, 4000, 8000, 16000);

        mockMvc.perform(get(API_PATH + "/compute/reservations")).andExpect(status().isUnauthorized());
        mockMvc.perform(get(API_PATH + "/compute/reservations").with(auth("compute-res-no-perm-" + shortId)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(API_PATH + "/compute/reservations")
                        .with(reader.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        MvcResult created = mockMvc.perform(post(API_PATH + "/compute/reservations")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.state").value("RESERVED"))
                .andReturn();
        long reservationId = readLong(created.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post(API_PATH + "/compute/reservations")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value((int) reservationId));
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from rh_compute_reservation where request_key = ?", Integer.class, requestKey))
                .isEqualTo(1);

        mockMvc.perform(post(API_PATH + "/compute/reservations")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reservationJson(requestKey, "task-quota-" + shortId, "project-quota-" + shortId, pool, 5000, 8000, 16000)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMPUTE_RESERVATION_REQUEST_CONFLICT"));
        mockMvc.perform(post(API_PATH + "/compute/reservations")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reservationJson("bad key " + shortId, "task-" + shortId, "project-" + shortId, pool, 4000, 8000, 16000)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_COMPUTE_REQUEST_KEY"));
        mockMvc.perform(post(API_PATH + "/compute/reservations")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reservationJson("res-zero-" + shortId, "task-" + shortId, "project-" + shortId, pool, 0, 8000, 16000)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mockMvc.perform(post(API_PATH + "/compute/reservations")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reservationJson("res-big-" + shortId, "task-" + shortId, "project-" + shortId, pool, 9000, 8000, 16000)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMPUTE_RESOURCE_BUDGET_EXCEEDED"));
        mockMvc.perform(post(API_PATH + "/compute/reservations")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reservationJson("res-nopool-" + shortId, "task-" + shortId, "project-" + shortId, "no-pool-" + shortId, 4000, 8000, 16000)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMPUTE_CAPACITY_UNAVAILABLE"));

        mockMvc.perform(get(API_PATH + "/compute/reservations/{reservationId}", 9_999_999L).with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMPUTE_RESERVATION_NOT_FOUND"));
        mockMvc.perform(post(API_PATH + "/compute/reservations/{reservationId}/cancel", 9_999_999L).with(actor.caller()))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete(API_PATH + "/compute/nodes/{nodeId}", nodeId).with(actor.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMPUTE_NODE_HAS_ACTIVE_RESERVATIONS"));
        mockMvc.perform(post(API_PATH + "/compute/reservations/{reservationId}/cancel", reservationId).with(reader.caller()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(API_PATH + "/compute/reservations/{reservationId}/cancel", reservationId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("CANCELLED"));
        mockMvc.perform(post(API_PATH + "/compute/reservations/{reservationId}/cancel", reservationId).with(actor.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMPUTE_RESERVATION_STATE_CONFLICT"));
        mockMvc.perform(delete(API_PATH + "/compute/nodes/{nodeId}", nodeId).with(actor.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMPUTE_NODE_STATE_CONFLICT"));
        mockMvc.perform(post(API_PATH + "/compute/nodes/{nodeId}/deactivate", nodeId).with(actor.caller()))
                .andExpect(status().isOk());
        mockMvc.perform(delete(API_PATH + "/compute/nodes/{nodeId}", nodeId).with(actor.caller()))
                .andExpect(status().isNoContent());
    }

    private long createReadyNode(TestActor actor, String pool, int maxConcurrency) throws Exception {
        MvcResult created = mockMvc.perform(post(API_PATH + "/compute/nodes")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nodeJson(pool, maxConcurrency)))
                .andExpect(status().isCreated())
                .andReturn();
        long nodeId = readLong(created.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post(API_PATH + "/compute/nodes/{nodeId}/probe", nodeId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(probeJson(maxConcurrency)))
                .andExpect(status().isOk());
        mockMvc.perform(post(API_PATH + "/compute/nodes/{nodeId}/activate", nodeId).with(actor.caller()))
                .andExpect(status().isOk());
        mockMvc.perform(post(API_PATH + "/compute/nodes/{nodeId}/health", nodeId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ONLINE\"}"))
                .andExpect(status().isOk());
        return nodeId;
    }

    private TestActor createActor(String prefix, String... permissions) throws Exception {
        String subject = prefix + "-" + UUID.randomUUID();
        RequestPostProcessor caller = auth(subject, permissions);
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        Number userId = JsonPath.read(me.getResponse().getContentAsString(), "$.id");
        return new TestActor(subject, userId.longValue(), caller);
    }

    private static String nodeJson(String poolCode, int maxConcurrency) {
        return "{\"name\":\"reservation node " + poolCode + "\",\"description\":\"quota node\","
                + "\"endpoint\":\"https://compute.example.test\",\"poolCode\":\"" + poolCode + "\","
                + "\"engines\":[\"threejs\"],\"taskKinds\":[\"build\"],"
                + "\"maxConcurrency\":" + maxConcurrency + ","
                + "\"cpuMillis\":8000,\"memoryBytes\":16000,\"scratchBytes\":32000}";
    }

    private static String probeJson(int maxConcurrency) {
        return "{\"workerId\":\"worker-res-1\",\"securityMode\":\"LOCAL_ACCEPTANCE\","
                + "\"engines\":[\"threejs\"],\"taskKinds\":[\"build\"],"
                + "\"cpuMillis\":8000,\"memoryBytes\":16000,\"scratchBytes\":32000,"
                + "\"maxConcurrency\":" + maxConcurrency + ",\"activeJobs\":0}";
    }

    private static String reservationJson(
            String requestKey,
            String taskKey,
            String projectKey,
            String poolCode,
            long cpuMillis,
            long memoryBytes,
            long scratchBytes) {
        return "{\"requestKey\":\"" + requestKey + "\",\"taskKey\":\"" + taskKey
                + "\",\"projectKey\":\"" + projectKey + "\",\"poolCode\":\"" + poolCode
                + "\",\"engine\":\"threejs\",\"taskKind\":\"build\","
                + "\"cpuMillis\":" + cpuMillis + ",\"memoryBytes\":" + memoryBytes
                + ",\"scratchBytes\":" + scratchBytes + "}";
    }

    private static long readLong(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }

    private record TestActor(String subject, long userId, RequestPostProcessor caller) {
    }
}
