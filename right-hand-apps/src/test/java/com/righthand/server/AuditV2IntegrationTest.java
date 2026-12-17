package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuditV2IntegrationTest {
    private static final String AUDIT_READ = "audit:read";
    private static final String AUDIT_MANAGE = "audit:manage";
    private static final String CSV_HEADER =
            "id,traceId,actorUserId,httpMethod,path,statusCode,outcome,durationMs,occurredAt";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void auditListFiltersByActorActionOutcomeTimeMethodStatusAndPath() throws Exception {
        String reader = unique("audit-v2-reader");
        String actorASubject = unique("audit-v2-actor-a");
        String actorBSubject = unique("audit-v2-actor-b");
        long actorA = ensureUser(actorASubject);
        long actorB = ensureUser(actorBSubject);
        String marker = unique("audit-v2-marker");
        Instant base = Instant.now().minusSeconds(3600);
        Instant t1 = base.plusSeconds(600);
        Instant t2 = base.plusSeconds(1200);
        Instant t3 = base.plusSeconds(1800);

        long createSuccessId = insertAudit(
                marker + "-create-success", actorA, "POST", API_PATH + "/" + marker + "/a",
                "CREATE", 201, "SUCCESS", 10, base);
        long updateFailureId = insertAudit(
                marker + "-update-failure", actorA, "PUT", API_PATH + "/" + marker + "/b",
                "UPDATE", 400, "FAILURE", 20, t1);
        long deleteSuccessId = insertAudit(
                marker + "-delete-success", actorA, "DELETE", API_PATH + "/" + marker + "/c",
                "DELETE", 204, "SUCCESS", 30, t2);
        long otherActorId = insertAudit(
                marker + "-other-actor", actorB, "POST", API_PATH + "/" + marker + "/d",
                "CREATE", 201, "SUCCESS", 40, t3);
        long createFailureId = insertAudit(
                marker + "-create-failure", actorA, "POST", API_PATH + "/" + marker + "/e",
                "CREATE", 409, "FAILURE", 50, t3);

        MvcResult all = list(reader, Map.of("path", marker, "size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(5))
                .andExpect(jsonPath("$.items.length()").value(5))
                .andReturn();
        List<Number> allIds = JsonPath.read(all.getResponse().getContentAsString(), "$.items[*].id");
        assertThat(allIds.stream().map(Number::longValue).toList()).containsExactly(
                createFailureId, otherActorId, deleteSuccessId, updateFailureId, createSuccessId);

        list(reader, Map.of("path", marker, "actorUserId", Long.toString(actorA), "size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(4));
        list(reader, Map.of("path", marker, "action", "CREATE", "size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3));
        list(reader, Map.of("path", marker, "outcome", "FAILURE", "size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));
        list(reader, Map.of("path", marker, "httpMethod", "post", "size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3));
        list(reader, Map.of("path", marker, "statusCode", "409", "size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) createFailureId))
                .andExpect(jsonPath("$.items[0].action").value("CREATE"));
        list(reader, Map.of("path", marker, "traceId", marker + "-update-failure"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) updateFailureId));
        list(reader, Map.of(
                        "path", marker,
                        "from", t1.toString(),
                        "to", t2.toString(),
                        "size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));
        list(reader, Map.of(
                        "path", marker,
                        "action", "CREATE",
                        "outcome", "SUCCESS",
                        "from", t3.toString(),
                        "size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) otherActorId));
        MvcResult paged = list(reader, Map.of("path", marker, "page", "0", "size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(5))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andReturn();
        List<Number> pagedIds = JsonPath.read(paged.getResponse().getContentAsString(), "$.items[*].id");
        assertThat(pagedIds.stream().map(Number::longValue).toList())
                .containsExactly(createFailureId, otherActorId);

        list(reader, Map.of("action", "BOGUS"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ACTION"));
        list(reader, Map.of("outcome", "MAYBE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_OUTCOME"));
        list(reader, Map.of("statusCode", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_CODE"));
        list(reader, Map.of("from", "not-a-time"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TIME"));
        list(reader, Map.of("from", t2.toString(), "to", t1.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TIME_RANGE"));
        list(reader, Map.of("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE"));
        list(reader, Map.of("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
        mockMvc.perform(get(API_PATH + "/audit-logs").param("path", marker))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get(API_PATH + "/audit-logs").param("path", marker)
                        .with(auth(unique("audit-v2-no-permission"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void auditDetailReturnsSingleRecordAndHandlesMissingAndPermission() throws Exception {
        String reader = unique("audit-v2-detail-reader");
        String marker = unique("audit-v2-detail");
        Instant occurredAt = Instant.now().minusSeconds(60);
        long id = insertAudit(
                marker, null, "PATCH", API_PATH + "/" + marker, "UPDATE", 200, "SUCCESS", 7, occurredAt);

        mockMvc.perform(get(API_PATH + "/audit-logs/{id}", id).with(auth(reader, AUDIT_READ)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) id))
                .andExpect(jsonPath("$.traceId").value(marker))
                .andExpect(jsonPath("$.action").value("UPDATE"))
                .andExpect(jsonPath("$.httpMethod").value("PATCH"))
                .andExpect(jsonPath("$.path").value(API_PATH + "/" + marker))
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.outcome").value("SUCCESS"))
                .andExpect(jsonPath("$.durationMs").value(7))
                .andExpect(jsonPath("$.occurredAt").isNotEmpty());
        mockMvc.perform(get(API_PATH + "/audit-logs/{id}", Long.MAX_VALUE).with(auth(reader, AUDIT_READ)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("AUDIT_LOG_NOT_FOUND"));
        mockMvc.perform(get(API_PATH + "/audit-logs/{id}", id))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get(API_PATH + "/audit-logs/{id}", id).with(auth(unique("audit-v2-detail-denied"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void recordedMutationsDeriveActionFromHttpMethod() throws Exception {
        String subject = unique("audit-v2-record-actor");
        long userId = ensureUser(subject);

        mockMvc.perform(post(API_PATH + "/notifications/read-all").with(auth(subject)))
                .andExpect(status().isOk());
        Map<String, Object> createRow = latestAuditRow(userId);
        assertThat(createRow.get("action")).isEqualTo("CREATE");
        assertThat(createRow.get("http_method")).isEqualTo("POST");
        assertThat(createRow.get("path")).isEqualTo(API_PATH + "/notifications/read-all");
        assertThat(createRow.get("outcome")).isEqualTo("SUCCESS");

        mockMvc.perform(put(API_PATH + "/notifications/preferences")
                        .with(auth(subject))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"preferences\":[{\"channel\":\"EMAIL\",\"enabled\":true}]}"))
                .andExpect(status().isOk());
        Map<String, Object> updateRow = latestAuditRow(userId);
        assertThat(updateRow.get("action")).isEqualTo("UPDATE");
        assertThat(updateRow.get("http_method")).isEqualTo("PUT");
        assertThat(updateRow.get("path")).isEqualTo(API_PATH + "/notifications/preferences");
    }

    @Test
    void auditExportHonoursFiltersWhileKeepingCsvColumns() throws Exception {
        String reader = unique("audit-v2-export-reader");
        String marker = unique("audit-v2-export");
        Instant now = Instant.now().minusSeconds(30);
        long oldId = insertAudit(
                marker + "-old", null, "PUT", API_PATH + "/" + marker + "/old",
                "UPDATE", 400, "FAILURE", 15, now.minusSeconds(600));
        long recentMatchId = insertAudit(
                marker + "-match", null, "PUT", API_PATH + "/" + marker + "/match",
                "UPDATE", 409, "FAILURE", 25, now);
        insertAudit(
                marker + "-success", null, "POST", API_PATH + "/" + marker + "/success",
                "CREATE", 201, "SUCCESS", 35, now);
        insertAudit(
                marker + "-wrong-method", null, "DELETE", API_PATH + "/" + marker + "/delete",
                "DELETE", 204, "SUCCESS", 45, now);

        MvcResult result = export(Map.of(
                "path", marker,
                "action", "UPDATE",
                "outcome", "FAILURE",
                "from", now.minusSeconds(60).toString()));
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        String[] lines = body.split("\n");
        assertThat(lines[0]).isEqualTo(CSV_HEADER);
        assertThat(lines).hasSize(2);
        assertThat(lines[1]).contains(marker + "-match");
        assertThat(body).doesNotContain(marker + "-old", marker + "-success", marker + "-wrong-method");
        assertThat(parseFirstColumn(lines[1])).isEqualTo(recentMatchId);

        MvcResult limited = export(Map.of(
                "path", marker, "action", "UPDATE", "outcome", "FAILURE", "limit", "1"));
        String[] limitedLines = limited.getResponse()
                .getContentAsString(StandardCharsets.UTF_8).split("\n");
        assertThat(limitedLines).hasSize(2);
        assertThat(limitedLines[1]).contains(marker + "-match");

        mockMvc.perform(get(API_PATH + "/audit-logs/export")
                        .with(auth(reader, AUDIT_READ))
                        .param("action", "BOGUS"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ACTION"));
        assertThat(oldId).isPositive();
        assertThat(recentMatchId).isPositive();
    }

    @Test
    void retentionPurgeRequiresAuditManageAndDeletesExpiredRows() throws Exception {
        String subject = unique("audit-v2-purge");
        long userId = ensureUser(subject);
        Instant oldTime = Instant.now().minusSeconds(91L * 24 * 3600);
        String oldTrace = unique("audit-v2-old");
        String recentTrace = unique("audit-v2-recent");
        insertAudit(oldTrace, userId, "POST", API_PATH + "/audit-v2/old",
                "CREATE", 200, "SUCCESS", 1, oldTime);
        insertAudit(recentTrace, userId, "POST", API_PATH + "/audit-v2/recent",
                "CREATE", 200, "SUCCESS", 1, Instant.now().minusSeconds(60));

        mockMvc.perform(post(API_PATH + "/audit-logs/retention/purge")
                        .with(auth(subject, AUDIT_READ)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(API_PATH + "/audit-logs/retention/purge"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(API_PATH + "/audit-logs/retention/purge")
                        .with(auth(subject, AUDIT_MANAGE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deletedRows").isNumber());

        assertThat(traceCount(oldTrace)).isZero();
        assertThat(traceCount(recentTrace)).isEqualTo(1);
    }

    private org.springframework.test.web.servlet.ResultActions list(
            String reader, Map<String, String> params) throws Exception {
        MockHttpServletRequestBuilder builder =
                get(API_PATH + "/audit-logs").with(auth(reader, AUDIT_READ));
        for (Map.Entry<String, String> entry : params.entrySet()) {
            builder.param(entry.getKey(), entry.getValue());
        }
        return mockMvc.perform(builder);
    }

    private MvcResult export(Map<String, String> params) throws Exception {
        MockHttpServletRequestBuilder builder = get(API_PATH + "/audit-logs/export")
                .with(auth(unique("audit-v2-export-reader"), AUDIT_READ));
        for (Map.Entry<String, String> entry : params.entrySet()) {
            builder.param(entry.getKey(), entry.getValue());
        }
        MvcResult started = mockMvc.perform(builder)
                .andExpect(request().asyncStarted())
                .andReturn();
        return mockMvc.perform(MockMvcRequestBuilders.asyncDispatch(started))
                .andExpect(status().isOk())
                .andReturn();
    }

    private Map<String, Object> latestAuditRow(long actorUserId) {
        return jdbcTemplate.queryForMap(
                "select action, http_method, path, outcome from rh_audit_log"
                        + " where actor_user_id = ? order by id desc limit 1",
                actorUserId);
    }

    private long insertAudit(
            String traceId,
            Long actorUserId,
            String httpMethod,
            String path,
            String action,
            int statusCode,
            String outcome,
            long durationMs,
            Instant occurredAt) {
        jdbcTemplate.update(
                "insert into rh_audit_log (trace_id, actor_user_id, http_method, path, action,"
                        + " status_code, outcome, duration_ms, occurred_at)"
                        + " values (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                traceId,
                actorUserId,
                httpMethod,
                path,
                action,
                statusCode,
                outcome,
                durationMs,
                OffsetDateTime.ofInstant(occurredAt, ZoneOffset.UTC));
        return jdbcTemplate.queryForObject(
                "select id from rh_audit_log where trace_id = ?", Long.class, traceId);
    }

    private long traceCount(String traceId) {
        return jdbcTemplate.queryForObject(
                "select count(*) from rh_audit_log where trace_id = ?", Long.class, traceId);
    }

    private long ensureUser(String subject) throws Exception {
        MvcResult result = mockMvc.perform(get(API_PATH + "/identity/me").with(auth(subject)))
                .andExpect(status().isOk())
                .andReturn();
        Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        return id.longValue();
    }

    private static long parseFirstColumn(String line) {
        int comma = line.indexOf(',');
        return Long.parseLong(comma < 0 ? line : line.substring(0, comma));
    }

    private static String unique(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().replace("-", "");
    }
}
