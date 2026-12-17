package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuditIntegrationTest {
    private static final String MANAGE = "model:manage";
    private static final String AUDIT_READ = "audit:read";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void createAndUpdateMutationsAreRecordedWithActorAndTrace() throws Exception {
        String subject = "audit-actor-" + uniqueSuffix();
        String code = "provider-" + uniqueSuffix();
        MvcResult created = mockMvc.perform(post(API_PATH + "/model-providers")
                        .with(auth(subject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(providerBody(code, "Provider " + code)))
                .andExpect(status().isCreated())
                .andReturn();
        String createdTraceId = traceId(created);
        long providerId = readLong(created.getResponse().getContentAsString(), "$.id");
        long actorUserId = localUserId(subject);

        List<AuditRow> createdRows = auditRows(createdTraceId);
        assertThat(createdRows).hasSize(1);
        AuditRow createdRow = createdRows.getFirst();
        assertThat(createdRow.id()).isPositive();
        assertThat(createdRow.traceId()).isEqualTo(createdTraceId);
        assertThat(createdRow.actorUserId()).isEqualTo(actorUserId);
        assertThat(createdRow.httpMethod()).isEqualTo("POST");
        assertThat(createdRow.path()).isEqualTo(API_PATH + "/model-providers");
        assertThat(createdRow.statusCode()).isEqualTo(201);
        assertThat(createdRow.outcome()).isEqualTo("SUCCESS");
        assertThat(createdRow.durationMs()).isNotNegative();
        assertThat(createdRow.occurredAt()).isNotNull();

        String updatedCode = "provider-updated-" + uniqueSuffix();
        MvcResult updated = mockMvc.perform(put(API_PATH + "/model-providers/" + providerId)
                        .with(auth(subject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(providerBody(updatedCode, "Updated provider")))
                .andExpect(status().isOk())
                .andReturn();
        String updatedTraceId = traceId(updated);
        List<AuditRow> updatedRows = auditRows(updatedTraceId);
        assertThat(updatedRows).hasSize(1);
        AuditRow updatedRow = updatedRows.getFirst();
        assertThat(updatedRow.actorUserId()).isEqualTo(actorUserId);
        assertThat(updatedRow.httpMethod()).isEqualTo("PUT");
        assertThat(updatedRow.path()).isEqualTo(API_PATH + "/model-providers/" + providerId);
        assertThat(updatedRow.statusCode()).isEqualTo(200);
        assertThat(updatedRow.outcome()).isEqualTo("SUCCESS");
    }

    @Test
    void failedMutationsAreRecordedAsFailure() throws Exception {
        String subject = "audit-failure-" + uniqueSuffix();
        MvcResult result = mockMvc.perform(post(API_PATH + "/model-providers")
                        .with(auth(subject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\" \",\"displayName\":\"\",\"protocol\":\"\","
                                + "\"baseUrl\":\"\",\"apiKeyEnv\":\"\",\"enabled\":null}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andReturn();
        String traceId = traceId(result);
        assertThat(traceId).isEqualTo(JsonPath.read(result.getResponse().getContentAsString(), "$.traceId"));

        List<AuditRow> rows = auditRows(traceId);
        assertThat(rows).hasSize(1);
        AuditRow row = rows.getFirst();
        assertThat(row.httpMethod()).isEqualTo("POST");
        assertThat(row.path()).isEqualTo(API_PATH + "/model-providers");
        assertThat(row.statusCode()).isEqualTo(400);
        assertThat(row.outcome()).isEqualTo("FAILURE");
        assertThat(row.actorUserId()).isEqualTo(localUserId(subject));
    }

    @Test
    void deniedMutationsAreRecordedWithFinalForbiddenStatus() throws Exception {
        String subject = "audit-denied-" + uniqueSuffix();
        String code = "provider-" + uniqueSuffix();
        MvcResult result = mockMvc.perform(post(API_PATH + "/model-providers")
                        .with(auth(subject))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(providerBody(code, "Denied provider")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andReturn();
        String traceId = traceId(result);

        List<AuditRow> rows = auditRows(traceId);
        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst().statusCode()).isEqualTo(403);
        assertThat(rows.getFirst().outcome()).isEqualTo("FAILURE");
        assertThat(rows.getFirst().actorUserId()).isEqualTo(localUserId(subject));
    }

    @Test
    void readRequestsAreNotRecorded() throws Exception {
        String subject = "audit-get-" + uniqueSuffix();
        MvcResult success = mockMvc.perform(get(API_PATH + "/model-providers")
                        .with(auth(subject, MANAGE)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(auditRows(traceId(success))).isEmpty();

        MvcResult failure = mockMvc.perform(get(API_PATH + "/model-providers")
                        .param("page", "-1")
                        .with(auth(subject, MANAGE)))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertThat(auditRows(traceId(failure))).isEmpty();
    }

    @Test
    void sensitiveHeadersBodyAndQueryAreNotStored() throws Exception {
        String subject = "audit-sensitive-" + uniqueSuffix();
        String marker = "secret-" + uniqueSuffix();
        String code = "provider-" + uniqueSuffix();
        MvcResult result = mockMvc.perform(post(API_PATH + "/model-providers")
                        .param("api_key", marker)
                        .header("Authorization", "Basic " + marker)
                        .header("X-Api-Key", marker)
                        .header("Cookie", "session=" + marker)
                        .with(auth(subject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(providerBody(code, "Provider " + marker)))
                .andExpect(status().isCreated())
                .andReturn();
        String traceId = traceId(result);

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select * from rh_audit_log where trace_id = ?", traceId);
        assertThat(rows).hasSize(1);
        Map<String, Object> row = rows.getFirst();
        assertThat(row.toString()).doesNotContain(marker);
        assertThat(row.values()).contains(API_PATH + "/model-providers");
    }

    @Test
    void auditLogsArePagedNewestFirstAndFilterableByActor() throws Exception {
        String actorA = "audit-page-a-" + uniqueSuffix();
        String actorB = "audit-page-b-" + uniqueSuffix();
        MvcResult first = createProvider(actorA, "provider-" + uniqueSuffix());
        MvcResult second = createProvider(actorA, "provider-" + uniqueSuffix());
        MvcResult third = createProvider(actorA, "provider-" + uniqueSuffix());
        MvcResult other = createProvider(actorB, "provider-" + uniqueSuffix());
        long actorAId = localUserId(actorA);
        long actorBId = localUserId(actorB);
        String reader = "audit-reader-" + uniqueSuffix();

        MvcResult firstPage = mockMvc.perform(get(API_PATH + "/audit-logs")
                        .param("actorUserId", Long.toString(actorAId))
                        .param("page", "0")
                        .param("size", "2")
                        .with(auth(reader, AUDIT_READ)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andReturn();
        String firstPageBody = firstPage.getResponse().getContentAsString();
        List<String> firstPageTraceIds = JsonPath.read(firstPageBody, "$.items[*].traceId");
        assertThat(firstPageTraceIds).containsExactly(traceId(third), traceId(second));
        List<Long> firstPageIds = JsonPath.read(firstPageBody, "$.items[*].id");
        assertThat(firstPageIds).isSortedAccordingTo(Comparator.reverseOrder());
        assertThat(((Number) JsonPath.read(firstPageBody, "$.items[0].actorUserId")).longValue())
                .isEqualTo(actorAId);
        assertThat((String) JsonPath.read(firstPageBody, "$.items[0].traceId")).isEqualTo(traceId(third));
        assertThat((String) JsonPath.read(firstPageBody, "$.items[0].httpMethod")).isEqualTo("POST");
        assertThat((String) JsonPath.read(firstPageBody, "$.items[0].path"))
                .isEqualTo(API_PATH + "/model-providers");
        assertThat(((Number) JsonPath.read(firstPageBody, "$.items[0].statusCode")).intValue()).isEqualTo(201);
        assertThat((String) JsonPath.read(firstPageBody, "$.items[0].outcome")).isEqualTo("SUCCESS");
        assertThat(((Number) JsonPath.read(firstPageBody, "$.items[0].durationMs")).longValue()).isNotNegative();
        assertThat((String) JsonPath.read(firstPageBody, "$.items[0].occurredAt")).isNotBlank();
        assertThat(JsonPath.<Object>read(firstPageBody, "$.items[0].id")).isNotNull();
        assertThat(JsonPath.<Object>read(firstPageBody, "$.items[0].actorUserId")).isNotNull();

        MvcResult secondPage = mockMvc.perform(get(API_PATH + "/audit-logs")
                        .param("actorUserId", Long.toString(actorAId))
                        .param("page", "1")
                        .param("size", "2")
                        .with(auth(reader, AUDIT_READ)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andReturn();
        List<String> secondPageTraceIds = JsonPath.read(
                secondPage.getResponse().getContentAsString(), "$.items[*].traceId");
        assertThat(secondPageTraceIds).containsExactly(traceId(first));

        MvcResult filteredB = mockMvc.perform(get(API_PATH + "/audit-logs")
                        .param("actorUserId", Long.toString(actorBId))
                        .param("size", "100")
                        .with(auth(reader, AUDIT_READ)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andReturn();
        List<String> filteredBTraceIds = JsonPath.read(
                filteredB.getResponse().getContentAsString(), "$.items[*].traceId");
        assertThat(filteredBTraceIds).containsExactly(traceId(other));
        assertThat(filteredBTraceIds)
                .doesNotContain(traceId(first), traceId(second), traceId(third));

        mockMvc.perform(get(API_PATH + "/audit-logs")
                        .param("size", "1")
                        .with(auth(reader, AUDIT_READ)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.total").isNumber());
    }

    @Test
    void auditLogQueryRequiresAuthenticationAndAuditReadAuthority() throws Exception {
        mockMvc.perform(get(API_PATH + "/audit-logs"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("X-Trace-Id"))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());

        mockMvc.perform(get(API_PATH + "/audit-logs")
                        .with(auth("audit-no-permission-" + uniqueSuffix())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());

        mockMvc.perform(get(API_PATH + "/audit-logs")
                        .with(auth("audit-model-only-" + uniqueSuffix(), MANAGE)))
                .andExpect(status().isForbidden());
    }

    @Test
    void auditReadPermissionIsSeededForMgtRoleOnly() throws Exception {
        String permissionCode = jdbcTemplate.queryForObject(
                "select code from rh_identity_permission where id = 11", String.class);
        assertThat(permissionCode).isEqualTo(AUDIT_READ);
        List<String> rolesWithPermission = jdbcTemplate.queryForList(
                "select r.code from rh_identity_role r "
                        + "join rh_identity_role_permission rp on rp.role_id = r.id "
                        + "where rp.permission_id = 11",
                String.class);
        assertThat(rolesWithPermission).containsExactly("MGT");

        MvcResult mgt = mockMvc.perform(get(API_PATH + "/identity/me").with(auth("mgt-subject")))
                .andExpect(status().isOk())
                .andReturn();
        List<String> mgtPermissions = JsonPath.read(
                mgt.getResponse().getContentAsString(), "$.permissions");
        assertThat(mgtPermissions).contains(AUDIT_READ);

        MvcResult regularUser = mockMvc.perform(get(API_PATH + "/identity/me")
                        .with(auth("audit-regular-" + uniqueSuffix())))
                .andExpect(status().isOk())
                .andReturn();
        List<String> regularPermissions = JsonPath.read(
                regularUser.getResponse().getContentAsString(), "$.permissions");
        assertThat(regularPermissions).doesNotContain(AUDIT_READ);
    }

    @Test
    void auditWriteFailureDoesNotChangeBusinessResponse() throws Exception {
        String subject = "audit-storage-failure-" + uniqueSuffix();
        // The 512-character audit path column rejects this request's path when the audit row is written.
        String overlongProviderId = "9".repeat(520);
        MvcResult result = mockMvc.perform(put(API_PATH + "/model-providers/" + overlongProviderId)
                        .with(auth(subject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(providerBody("provider-" + uniqueSuffix(), "Long path provider")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andReturn();
        String traceId = traceId(result);
        assertThat(auditRows(traceId)).isEmpty();
    }

    private MvcResult createProvider(String subject, String code) throws Exception {
        return mockMvc.perform(post(API_PATH + "/model-providers")
                        .with(auth(subject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(providerBody(code, "Provider " + code)))
                .andExpect(status().isCreated())
                .andReturn();
    }

    private List<AuditRow> auditRows(String traceId) {
        return jdbcTemplate.query(
                "select id, trace_id, actor_user_id, http_method, path, status_code, outcome, "
                        + "duration_ms, occurred_at from rh_audit_log where trace_id = ? order by id",
                (resultSet, rowNumber) -> new AuditRow(
                        resultSet.getLong("id"),
                        resultSet.getString("trace_id"),
                        resultSet.getObject("actor_user_id", Long.class),
                        resultSet.getString("http_method"),
                        resultSet.getString("path"),
                        resultSet.getInt("status_code"),
                        resultSet.getString("outcome"),
                        resultSet.getLong("duration_ms"),
                        resultSet.getObject("occurred_at")),
                traceId);
    }

    private long localUserId(String subject) {
        Long userId = jdbcTemplate.queryForObject(
                "select id from rh_identity_user where issuer = ? and subject = ?",
                Long.class,
                TestAuth.ISSUER,
                subject);
        assertThat(userId).isNotNull();
        return userId;
    }

    private static String traceId(MvcResult result) {
        String traceId = result.getResponse().getHeader("X-Trace-Id");
        assertThat(traceId).isNotBlank();
        return traceId;
    }

    private static String providerBody(String code, String displayName) {
        return "{\"code\":\"" + code + "\",\"displayName\":\"" + displayName + "\","
                + "\"protocol\":\"openai\",\"baseUrl\":\"https://api.example.test/v1\","
                + "\"apiKeyEnv\":\"PROVIDER_KEY\",\"enabled\":true}";
    }

    private static long readLong(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }

    private static String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private record AuditRow(
            long id,
            String traceId,
            Long actorUserId,
            String httpMethod,
            String path,
            int statusCode,
            String outcome,
            long durationMs,
            Object occurredAt) {
    }
}
