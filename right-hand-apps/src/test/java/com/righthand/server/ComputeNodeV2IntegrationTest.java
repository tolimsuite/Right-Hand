package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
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
class ComputeNodeV2IntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private static final String TEST_CA_PEM = String.join("\n",
            "-----BEGIN CERTIFICATE-----",
            "MIIDGjCCAgKgAwIBAgIJAMMtBy6qnvdpMA0GCSqGSIb3DQEBCwUAMDoxIzAhBgNV",
            "BAMMGlJpZ2h0IEhhbmQgQ29tcHV0ZSBUZXN0IENBMRMwEQYDVQQKDApSaWdodCBI",
            "YW5kMB4XDTI2MTIxNjA1NDAyN1oXDTM2MTIxMzA1NDAyN1owOjEjMCEGA1UEAwwa",
            "UmlnaHQgSGFuZCBDb21wdXRlIFRlc3QgQ0ExEzARBgNVBAoMClJpZ2h0IEhhbmQw",
            "ggEiMA0GCSqGSIb3DQEBAQUAA4IBDwAwggEKAoIBAQDsBR9Cv2MtkD5v9+M+vhFB",
            "re8ZyJnph7YiMP0FHE1LjWdkydG/rzxIuKu+s3hELxdtc6UBJm3mrRCiiWA4fXa0",
            "Da517xis0vUV7LgmCTrc4WNUWyb8A3falg8mvL/fAJGcmFQjOrZr8ceUvIfX0K0m",
            "tnHJA7Ec7MSz7KV2xPZumNAOZjnQkY4pzAYiLeUcMgnxNlvSlzA2iqkGo2L7WHMr",
            "mXu12NWpR41KjaK0wid+ZGJmaVZqdIQ7LvzQUkpF/leVy7gTIZTJM0eIFk2zTPDm",
            "tqjQ4FklvkcHaYtJ6lrRRAno8lZ5WVWTi008W7713YP4TycVOaj52pdXvUe9P/b5",
            "AgMBAAGjIzAhMA8GA1UdEwEB/wQFMAMBAf8wDgYDVR0PAQH/BAQDAgEGMA0GCSqG",
            "SIb3DQEBCwUAA4IBAQAeVczQ55yUk5QPCawQNkpff16u3wEFGJsuYPVkxlviLjfg",
            "PL5VAYYcBReO/E7kzwpntogVrgCeZ7z6ExCSWt9pho7k5HP7udjQSWX5TAGVP8XF",
            "TCmTRjW/rtBvUzb8rLG+5I2bn3yKR5kXz1l9fH7V8j+uZ+b1cbA7ordO1ineqbjJ",
            "6wSQUrtJP29PgSHGFToXJQQlmgK+ka+ZWAPfAW6qNUMh8V3CdApgf9Mduf6caETn",
            "adpELT2sJO5tm3IFJEMKIgMDet5VfUWRQtqz7/DJoGm5tu+YvAFxCTR0Ersq7dGC",
            "RUhozK/94lOBs7BPA2nL1MtM/rd9cCEBMEuDLB/8",
            "-----END CERTIFICATE-----",
            "");

    @Test
    void computePermissionsAreSeededForUserAndMgtRoles() throws Exception {
        Map<String, Object> read = jdbcTemplate.queryForMap(
                "select id from rh_identity_permission where code = 'compute:read'");
        Map<String, Object> manage = jdbcTemplate.queryForMap(
                "select id from rh_identity_permission where code = 'compute:manage'");
        assertThat(((Number) read.get("id")).longValue()).isEqualTo(110L);
        assertThat(((Number) manage.get("id")).longValue()).isEqualTo(111L);
        assertThat(permissionIdsForRole(1L)).contains(110L).doesNotContain(111L);
        assertThat(permissionIdsForRole(2L)).contains(110L, 111L);

        MvcResult mgtMe = mockMvc.perform(get(API_PATH + "/identity/me").with(auth("mgt-subject")))
                .andExpect(status().isOk())
                .andReturn();
        List<String> mgtPermissions = JsonPath.read(mgtMe.getResponse().getContentAsString(), "$.permissions");
        assertThat(mgtPermissions).contains("compute:read", "compute:manage");

        MvcResult userMe = mockMvc.perform(get(API_PATH + "/identity/me")
                        .with(auth("compute-role-user-" + UUID.randomUUID())))
                .andExpect(status().isOk())
                .andReturn();
        List<String> userPermissions = JsonPath.read(userMe.getResponse().getContentAsString(), "$.permissions");
        assertThat(userPermissions).contains("compute:read").doesNotContain("compute:manage");
    }

    @Test
    void nodeCreationListDetailUpdateAndDeletePersistChanges() throws Exception {
        TestActor manager = createActor("compute-node-manager", "compute:read", "compute:manage");
        TestActor reader = createActor("compute-node-reader", "compute:read");
        String shortId = UUID.randomUUID().toString().substring(0, 8);
        String pool = "pool-node-list-" + shortId;
        String name = "list-node-" + shortId;

        mockMvc.perform(get(API_PATH + "/compute/nodes")).andExpect(status().isUnauthorized());
        mockMvc.perform(get(API_PATH + "/compute/nodes").with(auth("compute-no-perm-" + shortId)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(post(API_PATH + "/compute/nodes")
                        .with(reader.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nodeJson(name, pool, 1)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(API_PATH + "/compute/nodes")
                        .with(manager.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").exists());
        mockMvc.perform(post(API_PATH + "/compute/nodes")
                        .with(manager.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nodeJson(name, pool, 1).replace("https://compute.example.test", "http://compute.example.test")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_COMPUTE_ENDPOINT"));

        MvcResult created = mockMvc.perform(post(API_PATH + "/compute/nodes")
                        .with(manager.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nodeJson(name, pool, 2)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.state").value("DRAFT"))
                .andExpect(jsonPath("$.healthStatus").value("UNCHECKED"))
                .andExpect(jsonPath("$.poolCode").value(pool))
                .andExpect(jsonPath("$.maxConcurrency").value(2))
                .andExpect(jsonPath("$.engines.length()").value(2))
                .andReturn();
        long nodeId = readLong(created.getResponse().getContentAsString(), "$.id");
        assertThat(created.getResponse().getHeader("Location"))
                .endsWith(API_PATH + "/compute/nodes/" + nodeId);

        mockMvc.perform(get(API_PATH + "/compute/nodes/{nodeId}", nodeId).with(reader.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value(name));
        mockMvc.perform(get(API_PATH + "/compute/nodes")
                        .with(reader.caller())
                        .param("keyword", name)
                        .param("poolCode", pool)
                        .param("state", "DRAFT")
                        .param("healthStatus", "UNCHECKED")
                        .param("page", "0")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) nodeId));
        mockMvc.perform(get(API_PATH + "/compute/nodes").with(reader.caller()).param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE"));
        mockMvc.perform(get(API_PATH + "/compute/nodes").with(reader.caller()).param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
        mockMvc.perform(get(API_PATH + "/compute/nodes").with(reader.caller()).param("state", "BOGUS"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_COMPUTE_NODE_STATE"));
        mockMvc.perform(get(API_PATH + "/compute/nodes/{nodeId}", 9_999_999L).with(reader.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMPUTE_NODE_NOT_FOUND"));

        mockMvc.perform(put(API_PATH + "/compute/nodes/{nodeId}", nodeId)
                        .with(manager.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nodeJson(name + "-updated", pool, 2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value(name + "-updated"))
                .andExpect(jsonPath("$.state").value("DRAFT"));

        mockMvc.perform(delete(API_PATH + "/compute/nodes/{nodeId}", nodeId).with(manager.caller()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(API_PATH + "/compute/nodes/{nodeId}", nodeId).with(reader.caller()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(API_PATH + "/compute/nodes")
                        .with(reader.caller())
                        .param("keyword", name + "-updated"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void nodeActivationEnforcesProbeAndStateTransitions() throws Exception {
        TestActor actor = createActor("compute-node-flow", "compute:read", "compute:manage");
        String shortId = UUID.randomUUID().toString().substring(0, 8);
        String pool = "pool-node-flow-" + shortId;
        MvcResult created = mockMvc.perform(post(API_PATH + "/compute/nodes")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nodeJson("flow-node-" + shortId, pool, 1)))
                .andExpect(status().isCreated())
                .andReturn();
        long nodeId = readLong(created.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post(API_PATH + "/compute/nodes/{nodeId}/activate", nodeId).with(actor.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMPUTE_NODE_STATE_CONFLICT"));
        mockMvc.perform(post(API_PATH + "/compute/nodes/{nodeId}/probe", nodeId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(probeJson(1, 8000, 16000, 32000, "[\"threejs\"]", "[\"build\",\"scene_assistant\"]")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMPUTE_PROBE_CAPABILITY_MISMATCH"));
        mockMvc.perform(post(API_PATH + "/compute/nodes/{nodeId}/probe", nodeId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(probeJson(1, 4000, 16000, 32000, "[\"threejs\",\"blender\"]", "[\"build\",\"scene_assistant\"]")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMPUTE_PROBE_CAPACITY_MISMATCH"));
        mockMvc.perform(get(API_PATH + "/compute/nodes/{nodeId}/probes", nodeId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));

        MvcResult probe = mockMvc.perform(post(API_PATH + "/compute/nodes/{nodeId}/probe", nodeId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(probeJson(1, 8000, 16000, 32000, "[\"threejs\",\"blender\"]", "[\"build\",\"scene_assistant\"]")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodeId").value((int) nodeId))
                .andExpect(jsonPath("$.workerId").value("worker-test-1"))
                .andReturn();
        long probeId = readLong(probe.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(get(API_PATH + "/compute/nodes/{nodeId}", nodeId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("VERIFIED"))
                .andExpect(jsonPath("$.workerId").value("worker-test-1"))
                .andExpect(jsonPath("$.probeValidUntil").isNotEmpty());
        mockMvc.perform(get(API_PATH + "/compute/nodes/{nodeId}/probes", nodeId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) probeId));

        jdbcTemplate.update(
                "update rh_compute_node set probe_valid_until = ? where id = ?",
                Timestamp.from(Instant.now().minusSeconds(3600)),
                nodeId);
        mockMvc.perform(post(API_PATH + "/compute/nodes/{nodeId}/activate", nodeId).with(actor.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMPUTE_NODE_PROBE_EXPIRED"));
        mockMvc.perform(post(API_PATH + "/compute/nodes/{nodeId}/probe", nodeId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(probeJson(1, 8000, 16000, 32000, "[\"threejs\",\"blender\"]", "[\"build\",\"scene_assistant\"]")))
                .andExpect(status().isOk());
        mockMvc.perform(post(API_PATH + "/compute/nodes/{nodeId}/activate", nodeId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("ACTIVE"))
                .andExpect(jsonPath("$.healthStatus").value("UNCHECKED"));
        mockMvc.perform(post(API_PATH + "/compute/nodes/{nodeId}/probe", nodeId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(probeJson(1, 8000, 16000, 32000, "[\"threejs\",\"blender\"]", "[\"build\",\"scene_assistant\"]")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMPUTE_NODE_STATE_CONFLICT"));

        mockMvc.perform(post(API_PATH + "/compute/nodes/{nodeId}/health", nodeId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"UNCHECKED\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_COMPUTE_HEALTH_STATUS"));
        mockMvc.perform(post(API_PATH + "/compute/nodes/{nodeId}/health", nodeId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ONLINE\",\"message\":\"scheduler probe\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ONLINE"));
        mockMvc.perform(get(API_PATH + "/compute/nodes/{nodeId}", nodeId).with(actor.caller()))
                .andExpect(jsonPath("$.healthStatus").value("ONLINE"))
                .andExpect(jsonPath("$.healthCheckedAt").isNotEmpty());
        mockMvc.perform(get(API_PATH + "/compute/nodes/{nodeId}/health-records", nodeId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));

        mockMvc.perform(post(API_PATH + "/compute/nodes/{nodeId}/maintenance", nodeId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("MAINTENANCE"))
                .andExpect(jsonPath("$.healthStatus").value("UNCHECKED"));
        mockMvc.perform(post(API_PATH + "/compute/nodes/{nodeId}/maintenance", nodeId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMPUTE_NODE_STATE_CONFLICT"));
        mockMvc.perform(post(API_PATH + "/compute/nodes/{nodeId}/maintenance", nodeId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("ACTIVE"));
        mockMvc.perform(post(API_PATH + "/compute/nodes/{nodeId}/health", nodeId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ONLINE\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post(API_PATH + "/compute/nodes/{nodeId}/deactivate", nodeId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("INACTIVE"));
        mockMvc.perform(post(API_PATH + "/compute/nodes/{nodeId}/activate", nodeId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("ACTIVE"));
        mockMvc.perform(put(API_PATH + "/compute/nodes/{nodeId}", nodeId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nodeJson("flow-node-updated-" + shortId, pool, 1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMPUTE_NODE_STATE_CONFLICT"));
        mockMvc.perform(post(API_PATH + "/compute/nodes/{nodeId}/deactivate", nodeId).with(actor.caller()))
                .andExpect(status().isOk());
        mockMvc.perform(put(API_PATH + "/compute/nodes/{nodeId}", nodeId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nodeJson("flow-node-updated-" + shortId, pool, 1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("DRAFT"))
                .andExpect(jsonPath("$.probeValidUntil").doesNotExist());
        mockMvc.perform(post(API_PATH + "/compute/nodes/{nodeId}/activate", nodeId).with(actor.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMPUTE_NODE_STATE_CONFLICT"));
        mockMvc.perform(delete(API_PATH + "/compute/nodes/{nodeId}", nodeId).with(actor.caller()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(API_PATH + "/compute/nodes/{nodeId}", nodeId).with(actor.caller()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(API_PATH + "/compute/nodes/{nodeId}/probes", 9_999_999L).with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMPUTE_NODE_NOT_FOUND"));
    }

    @Test
    void certificateInspectionValidatesAuthorityCertificates() throws Exception {
        TestActor manager = createActor("compute-cert-manager", "compute:read", "compute:manage");
        TestActor reader = createActor("compute-cert-reader", "compute:read");
        MvcResult result = mockMvc.perform(post(API_PATH + "/compute/certificates/inspect")
                        .with(manager.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pemJson(TEST_CA_PEM)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1))
                .andExpect(jsonPath("$.certificates[0].ca").value(true))
                .andExpect(jsonPath("$.certificates[0].currentlyValid").value(true))
                .andExpect(jsonPath("$.certificates[0].subject").isNotEmpty())
                .andReturn();
        String sha256 = JsonPath.read(result.getResponse().getContentAsString(), "$.certificates[0].sha256");
        assertThat(sha256).hasSize(64);
        mockMvc.perform(post(API_PATH + "/compute/certificates/inspect")
                        .with(reader.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pemJson(TEST_CA_PEM)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(API_PATH + "/compute/certificates/inspect")
                        .with(manager.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pemJson("not a certificate")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_COMPUTE_CERTIFICATE"));
        mockMvc.perform(post(API_PATH + "/compute/certificates/inspect")
                        .with(manager.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pemJson("-----BEGIN PRIVATE KEY-----\nAAAA\n-----END PRIVATE KEY-----")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_COMPUTE_CERTIFICATE"));
        mockMvc.perform(post(API_PATH + "/compute/certificates/inspect")
                        .with(manager.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    private List<Long> permissionIdsForRole(long roleId) {
        return jdbcTemplate.queryForList(
                "select permission_id from rh_identity_role_permission where role_id = ?",
                Long.class,
                roleId);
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

    private static String nodeJson(String name, String poolCode, int maxConcurrency) {
        return "{\"name\":\"" + name + "\",\"description\":\"integration node\","
                + "\"endpoint\":\"https://compute.example.test\",\"poolCode\":\"" + poolCode + "\","
                + "\"engines\":[\"threejs\",\"blender\"],"
                + "\"taskKinds\":[\"build\",\"scene_assistant\"],"
                + "\"maxConcurrency\":" + maxConcurrency + ","
                + "\"cpuMillis\":8000,\"memoryBytes\":16000,\"scratchBytes\":32000}";
    }

    private static String probeJson(
            int maxConcurrency,
            long cpuMillis,
            long memoryBytes,
            long scratchBytes,
            String engines,
            String taskKinds) {
        return "{\"workerId\":\"worker-test-1\",\"securityMode\":\"LOCAL_ACCEPTANCE\","
                + "\"engines\":" + engines + ",\"taskKinds\":" + taskKinds + ","
                + "\"cpuMillis\":" + cpuMillis + ",\"memoryBytes\":" + memoryBytes + ","
                + "\"scratchBytes\":" + scratchBytes + ",\"maxConcurrency\":" + maxConcurrency + ","
                + "\"activeJobs\":0,\"message\":\"probe ok\"}";
    }

    private static String pemJson(String pem) {
        return "{\"pem\":\"" + pem.replace("\\", "\\\\").replace("\n", "\\n") + "\"}";
    }

    private static long readLong(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }

    private record TestActor(String subject, long userId, RequestPostProcessor caller) {
    }
}
