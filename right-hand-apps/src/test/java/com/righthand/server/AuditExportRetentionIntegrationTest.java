package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.audit.infrastructure.persistence.AuditLogRepository;
import com.righthand.audit.service.AuditRetentionScheduler;
import com.righthand.audit.service.AuditRetentionService;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(AuditExportRetentionIntegrationTest.FixedClockConfiguration.class)
class AuditExportRetentionIntegrationTest {
    private static final String EXPORT_PATH = API_PATH + "/audit-logs/export";
    private static final String AUDIT_READ = "audit:read";
    private static final String READER = "audit-export-reader";
    private static final Instant NOW = Instant.parse("2026-03-01T00:00:00Z");
    private static final List<String> CSV_COLUMNS = List.of(
            "id",
            "traceId",
            "actorUserId",
            "httpMethod",
            "path",
            "statusCode",
            "outcome",
            "durationMs",
            "occurredAt");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private AuditRetentionService auditRetentionService;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @DynamicPropertySource
    static void auditExportDatabase(DynamicPropertyRegistry registry) {
        registry.add(
                "spring.datasource.url",
                () -> "jdbc:h2:mem:right_hand_audit_export;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
    }

    @BeforeEach
    void clearAuditLog() {
        jdbcTemplate.update("delete from rh_audit_log");
    }

    @Test
    void csvExportWritesHeaderAndRowsWithListFieldsNewestFirst() throws Exception {
        long actorUserId = localUserId("audit-export-actor-" + uniqueSuffix());
        Instant older = NOW.minusSeconds(120);
        Instant newer = NOW.minusSeconds(30);
        String olderTrace = "trace-csv-older-" + uniqueSuffix();
        String newerTrace = "trace-csv-newer-" + uniqueSuffix();
        long olderId = insertAudit(
                olderTrace, actorUserId, "POST", API_PATH + "/projects", 201, "SUCCESS", 12L, older);
        long newerId = insertAudit(
                newerTrace, null, "DELETE", API_PATH + "/projects/9", 204, "SUCCESS", 5L, newer);

        MvcResult result = export(null, null, null, null, null);

        assertThat(result.getResponse().getContentType()).isEqualTo("text/csv;charset=UTF-8");
        assertThat(result.getResponse().getHeader("Content-Disposition"))
                .isEqualTo("attachment; filename=audit-logs.csv");
        List<List<String>> records = parseCsv(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertThat(records).hasSize(3);
        assertThat(records.get(0)).containsExactlyElementsOf(CSV_COLUMNS);
        assertThat(records.get(1)).containsExactly(
                Long.toString(newerId),
                newerTrace,
                "",
                "DELETE",
                API_PATH + "/projects/9",
                "204",
                "SUCCESS",
                "5",
                newer.toString());
        assertThat(records.get(2)).containsExactly(
                Long.toString(olderId),
                olderTrace,
                Long.toString(actorUserId),
                "POST",
                API_PATH + "/projects",
                "201",
                "SUCCESS",
                "12",
                older.toString());
    }

    @Test
    void ndjsonExportWritesOneJsonObjectPerLineWithListFieldsNewestFirst() throws Exception {
        Instant older = NOW.minusSeconds(90);
        Instant newer = NOW.minusSeconds(20);
        String olderTrace = "trace-ndjson-older-" + uniqueSuffix();
        String newerTrace = "trace-ndjson-newer-" + uniqueSuffix();
        long olderId = insertAudit(
                olderTrace, null, "PATCH", API_PATH + "/models/a", 400, "FAILURE", 33L, older);
        long newerId = insertAudit(
                newerTrace, null, "POST", API_PATH + "/models", 201, "SUCCESS", 7L, newer);

        MvcResult result = export("ndjson", null, null, null, null);

        assertThat(result.getResponse().getContentType()).isEqualTo("application/x-ndjson");
        assertThat(result.getResponse().getHeader("Content-Disposition"))
                .isEqualTo("attachment; filename=audit-logs.ndjson");
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(body).endsWith("\n");
        String[] lines = body.split("\n");
        assertThat(lines).hasSize(2);
        Map<String, Object> newerRow = JsonPath.read(lines[0], "$");
        assertThat(newerRow.keySet()).containsExactlyInAnyOrderElementsOf(CSV_COLUMNS);
        assertThat(((Number) newerRow.get("id")).longValue()).isEqualTo(newerId);
        assertThat(newerRow.get("traceId")).isEqualTo(newerTrace);
        assertThat(newerRow.get("actorUserId")).isNull();
        assertThat(newerRow.get("httpMethod")).isEqualTo("POST");
        assertThat(newerRow.get("path")).isEqualTo(API_PATH + "/models");
        assertThat(((Number) newerRow.get("statusCode")).intValue()).isEqualTo(201);
        assertThat(newerRow.get("outcome")).isEqualTo("SUCCESS");
        assertThat(((Number) newerRow.get("durationMs")).longValue()).isEqualTo(7L);
        assertThat(newerRow.get("occurredAt")).isEqualTo(newer.toString());

        Map<String, Object> olderRow = JsonPath.read(lines[1], "$");
        assertThat(((Number) olderRow.get("id")).longValue()).isEqualTo(olderId);
        assertThat(olderRow.get("httpMethod")).isEqualTo("PATCH");
        assertThat(olderRow.get("path")).isEqualTo(API_PATH + "/models/a");
        assertThat(((Number) olderRow.get("statusCode")).intValue()).isEqualTo(400);
        assertThat(olderRow.get("outcome")).isEqualTo("FAILURE");
    }

    @Test
    void csvAndNdjsonEscapeCommasQuotesAndLineBreaks() throws Exception {
        String specialPath = API_PATH + "/items/a,b \"quoted\"\nnext\rline";
        String specialTrace = "trace-\"quoted\",comma";
        Instant occurredAt = NOW.minusSeconds(10);
        long id = insertAudit(specialTrace, null, "PUT", specialPath, 200, "SUCCESS", 4L, occurredAt);

        MvcResult csv = export("csv", null, null, null, null);
        String csvBody = csv.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(csvBody).contains("\"" + specialPath.replace("\"", "\"\"") + "\"");
        List<List<String>> records = parseCsv(csvBody);
        assertThat(records).hasSize(2);
        assertThat(records.get(1)).containsExactly(
                Long.toString(id),
                specialTrace,
                "",
                "PUT",
                specialPath,
                "200",
                "SUCCESS",
                "4",
                occurredAt.toString());

        MvcResult ndjson = export("ndjson", null, null, null, null);
        String ndjsonBody = ndjson.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(ndjsonBody.split("\n")).hasSize(1);
        Map<String, Object> row = JsonPath.read(ndjsonBody.strip(), "$");
        assertThat(row.get("traceId")).isEqualTo(specialTrace);
        assertThat(row.get("path")).isEqualTo(specialPath);
    }

    @Test
    void exportFiltersByActorTimeRangeAndLimitWithInclusiveBounds() throws Exception {
        long actorAId = localUserId("audit-export-filter-a-" + uniqueSuffix());
        long actorBId = localUserId("audit-export-filter-b-" + uniqueSuffix());
        Instant t0 = NOW.minusSeconds(300);
        Instant t1 = NOW.minusSeconds(200);
        Instant t2 = NOW.minusSeconds(100);
        insertAudit("filter-a0", actorAId, "POST", API_PATH + "/a/0", 200, "SUCCESS", 1L, t0);
        insertAudit("filter-a1", actorAId, "POST", API_PATH + "/a/1", 200, "SUCCESS", 1L, t1);
        insertAudit("filter-a2", actorAId, "POST", API_PATH + "/a/2", 200, "SUCCESS", 1L, t2);
        insertAudit("filter-a2-later", actorAId, "POST", API_PATH + "/a/3", 200, "SUCCESS", 1L, t2);
        insertAudit("filter-b1", actorBId, "POST", API_PATH + "/b/1", 200, "SUCCESS", 1L, t1);

        MvcResult inclusive = export(null, actorAId, t1.toString(), t2.toString(), null);
        assertThat(traceIds(parseCsv(
                inclusive.getResponse().getContentAsString(StandardCharsets.UTF_8))))
                .containsExactly("filter-a2-later", "filter-a2", "filter-a1");

        MvcResult limited = export(null, actorAId, t1.toString(), t2.toString(), 2);
        assertThat(traceIds(parseCsv(
                limited.getResponse().getContentAsString(StandardCharsets.UTF_8))))
                .containsExactly("filter-a2-later", "filter-a2");

        MvcResult toBoundary = export(null, null, t0.toString(), t1.toString(), null);
        assertThat(traceIds(parseCsv(
                toBoundary.getResponse().getContentAsString(StandardCharsets.UTF_8))))
                .containsExactly("filter-b1", "filter-a1", "filter-a0");

        MvcResult fromBoundary = export(null, null, t2.toString(), null, null);
        assertThat(traceIds(parseCsv(
                fromBoundary.getResponse().getContentAsString(StandardCharsets.UTF_8))))
                .containsExactly("filter-a2-later", "filter-a2");
    }

    @Test
    void exportStreamsLargeDatasetAcrossPagesAndHonoursLimit() throws Exception {
        int rowCount = 1200;
        Instant base = NOW.minusSeconds(10_000);
        List<Object[]> rows = new ArrayList<>();
        for (int i = 0; i < rowCount; i++) {
            rows.add(new Object[] {
                String.format("bulk-%04d", i),
                null,
                "POST",
                API_PATH + "/bulk/" + i,
                200,
                "SUCCESS",
                (long) i,
                OffsetDateTime.ofInstant(base.plusSeconds(i), ZoneOffset.UTC)
            });
        }
        jdbcTemplate.batchUpdate(
                "insert into rh_audit_log (trace_id, actor_user_id, http_method, path, status_code,"
                        + " outcome, duration_ms, occurred_at) values (?, ?, ?, ?, ?, ?, ?, ?)",
                rows);

        MvcResult all = export(null, null, null, null, null);
        List<List<String>> allRecords = parseCsv(
                all.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertThat(allRecords).hasSize(rowCount + 1);
        List<String> allTraces = traceIds(allRecords);
        assertThat(allTraces).hasSize(rowCount).doesNotHaveDuplicates();
        assertThat(allTraces.getFirst()).isEqualTo("bulk-1199");
        assertThat(allTraces.get(500)).isEqualTo("bulk-0699");
        assertThat(allTraces.getLast()).isEqualTo("bulk-0000");

        MvcResult limited = export(null, null, null, null, 750);
        List<List<String>> limitedRecords = parseCsv(
                limited.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertThat(limitedRecords).hasSize(751);
        List<String> limitedTraces = traceIds(limitedRecords);
        assertThat(limitedTraces.getFirst()).isEqualTo("bulk-1199");
        assertThat(limitedTraces.getLast()).isEqualTo("bulk-0450");
    }

    @Test
    void exportOfEmptyDatasetReturnsHeaderOnlyCsvAndEmptyNdjson() throws Exception {
        MvcResult csv = export(null, null, null, null, null);
        assertThat(csv.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .isEqualTo(String.join(",", CSV_COLUMNS) + "\n");

        MvcResult ndjson = export("ndjson", null, null, null, null);
        assertThat(ndjson.getResponse().getContentAsString(StandardCharsets.UTF_8)).isEmpty();
    }

    @Test
    void exportRequiresAuthenticationAndAuditReadAuthority() throws Exception {
        mockMvc.perform(get(EXPORT_PATH))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("X-Trace-Id"))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(get(EXPORT_PATH).param("format", "xml"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(get(EXPORT_PATH).with(auth("audit-export-no-permission-" + uniqueSuffix())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(get(EXPORT_PATH)
                        .with(auth("audit-export-model-only-" + uniqueSuffix(), "model:manage")))
                .andExpect(status().isForbidden());
    }

    @Test
    void exportRejectsUnknownFormat() throws Exception {
        mockMvc.perform(get(EXPORT_PATH).with(auth(READER, AUDIT_READ)).param("format", "xml"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_EXPORT_FORMAT"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());

        mockMvc.perform(get(EXPORT_PATH).with(auth(READER, AUDIT_READ)).param("format", "json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_EXPORT_FORMAT"));
    }

    @Test
    void exportRejectsMalformedAndReversedTimeBounds() throws Exception {
        mockMvc.perform(get(EXPORT_PATH).with(auth(READER, AUDIT_READ)).param("from", "not-an-instant"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TIME"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());

        mockMvc.perform(get(EXPORT_PATH).with(auth(READER, AUDIT_READ)).param("to", "2026-02-30T00:00:00Z"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TIME"));

        mockMvc.perform(get(EXPORT_PATH)
                        .with(auth(READER, AUDIT_READ))
                        .param("from", "2026-03-02T00:00:00Z")
                        .param("to", "2026-03-01T00:00:00Z"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TIME_RANGE"));
    }

    @Test
    void exportRejectsOutOfRangeLimitAndActorUserId() throws Exception {
        mockMvc.perform(get(EXPORT_PATH).with(auth(READER, AUDIT_READ)).param("limit", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_LIMIT"));

        mockMvc.perform(get(EXPORT_PATH).with(auth(READER, AUDIT_READ)).param("limit", "10001"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_LIMIT"));

        mockMvc.perform(get(EXPORT_PATH).with(auth(READER, AUDIT_READ)).param("actorUserId", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ACTOR_USER_ID"));

        mockMvc.perform(get(EXPORT_PATH).with(auth(READER, AUDIT_READ)).param("limit", "many"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

        MvcResult maxLimit = export(null, null, null, null, 10_000);
        assertThat(maxLimit.getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void retentionPurgeDeletesOnlyRowsOlderThanDefaultWindowAndIsIdempotent() throws Exception {
        Instant cutoff = NOW.minus(Duration.ofDays(90));
        insertAudit("retention-old", null, "POST", API_PATH + "/old", 200, "SUCCESS", 1L, cutoff.minusSeconds(1));
        insertAudit("retention-boundary", null, "POST", API_PATH + "/boundary", 200, "SUCCESS", 1L, cutoff);
        insertAudit("retention-new", null, "POST", API_PATH + "/new", 200, "SUCCESS", 1L, cutoff.plusSeconds(1));

        long firstRun = auditRetentionService.purgeExpired();

        assertThat(firstRun).isEqualTo(1);
        assertThat(auditTraceIds()).containsExactlyInAnyOrder("retention-boundary", "retention-new");
        assertThat(auditRetentionService.purgeExpired()).isZero();
        assertThat(auditTraceIds()).containsExactlyInAnyOrder("retention-boundary", "retention-new");
    }

    @Test
    void retentionConfigurationRejectsInvalidRetentionDaysAndDelay() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        assertThatThrownBy(() -> new AuditRetentionService(auditLogRepository, clock, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("right-hand.audit.retention-days");
        assertThatThrownBy(() -> new AuditRetentionService(auditLogRepository, clock, -1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("right-hand.audit.retention-days");
        assertThatThrownBy(() -> new AuditRetentionScheduler(auditRetentionService, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("right-hand.audit.retention-delay-ms");
        assertThatThrownBy(() -> new AuditRetentionScheduler(auditRetentionService, -1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("right-hand.audit.retention-delay-ms");
    }

    @Test
    void retentionSchedulerIsDisabledInTestProfile() {
        assertThat(applicationContext.getEnvironment().getProperty("right-hand.audit.retention-enabled"))
                .isEqualTo("false");
        assertThat(applicationContext.getBeanNamesForType(AuditRetentionScheduler.class)).isEmpty();
        assertThat(applicationContext.getBeansOfType(AuditRetentionService.class)).hasSize(1);
    }

    private MvcResult export(String format, Long actorUserId, String from, String to, Integer limit) throws Exception {
        MockHttpServletRequestBuilder builder = get(EXPORT_PATH).with(auth(READER, AUDIT_READ));
        if (format != null) {
            builder.param("format", format);
        }
        if (actorUserId != null) {
            builder.param("actorUserId", actorUserId.toString());
        }
        if (from != null) {
            builder.param("from", from);
        }
        if (to != null) {
            builder.param("to", to);
        }
        if (limit != null) {
            builder.param("limit", limit.toString());
        }
        MvcResult started = mockMvc.perform(builder)
                .andExpect(request().asyncStarted())
                .andReturn();
        return mockMvc.perform(asyncDispatch(started))
                .andExpect(status().isOk())
                .andReturn();
    }

    private long localUserId(String subject) throws Exception {
        MvcResult result = mockMvc.perform(get(API_PATH + "/identity/me").with(auth(subject)))
                .andExpect(status().isOk())
                .andReturn();
        Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        return id.longValue();
    }

    private long insertAudit(
            String traceId,
            Long actorUserId,
            String httpMethod,
            String path,
            int statusCode,
            String outcome,
            long durationMs,
            Instant occurredAt) {
        jdbcTemplate.update(
                "insert into rh_audit_log (trace_id, actor_user_id, http_method, path, status_code,"
                        + " outcome, duration_ms, occurred_at) values (?, ?, ?, ?, ?, ?, ?, ?)",
                traceId,
                actorUserId,
                httpMethod,
                path,
                statusCode,
                outcome,
                durationMs,
                OffsetDateTime.ofInstant(occurredAt, ZoneOffset.UTC));
        return jdbcTemplate.queryForObject(
                "select id from rh_audit_log where trace_id = ?", Long.class, traceId);
    }

    private List<String> auditTraceIds() {
        return jdbcTemplate.queryForList("select trace_id from rh_audit_log", String.class);
    }

    private static List<String> traceIds(List<List<String>> records) {
        return records.stream().skip(1).map(record -> record.get(1)).toList();
    }

    private static List<List<String>> parseCsv(String content) {
        List<List<String>> records = new ArrayList<>();
        List<String> record = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < content.length(); i++) {
            char current = content.charAt(i);
            if (quoted) {
                if (current == '"') {
                    if (i + 1 < content.length() && content.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    field.append(current);
                }
            } else if (current == '"') {
                quoted = true;
            } else if (current == ',') {
                record.add(field.toString());
                field.setLength(0);
            } else if (current == '\n') {
                record.add(field.toString());
                field.setLength(0);
                records.add(record);
                record = new ArrayList<>();
            } else if (current != '\r') {
                field.append(current);
            }
        }
        if (field.length() > 0 || !record.isEmpty()) {
            record.add(field.toString());
            records.add(record);
        }
        return records;
    }

    private static String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    @TestConfiguration
    static class FixedClockConfiguration {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }
}
