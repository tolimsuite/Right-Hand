package com.righthand.apps;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.apps.TestAuth.auth;
import static com.righthand.apps.TestAuth.mgtAuth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.billing.service.account.BillingService;
import java.math.BigDecimal;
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
class BillingRefundV2IntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private BillingService billingService;

    @Test
    void failureRefundByBusinessOrTraceIsAuditedAndRestoresHold() throws Exception {
        TestActor mgt = createActor("billing-refund-mgt", "billing:refund");
        TestActor user = createActor("billing-refund-user", "billing:read");
        fundAccount(user, "100.0000");
        String bizType = "BILLREF_" + shortId();
        long bizId = 700001L;
        String trace = "refund-trace-" + shortId();
        billingService.reserve(user.userId(), bizId, trace, new BigDecimal("12.5000"), bizType);

        String previewBody = mockMvc.perform(get(API_PATH + "/mgt/billing/failure-refunds/preview")
                        .with(mgt.caller())
                        .param("bizType", bizType)
                        .param("bizId", Long.toString(bizId)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(readDecimal(previewBody, "$.eligibleAmount")).isEqualByComparingTo("12.5000");
        assertThat(readDecimal(previewBody, "$.outstandingFrozenAmount")).isEqualByComparingTo("12.5000");
        assertThat(readDecimal(previewBody, "$.frozenAmount")).isEqualByComparingTo("12.5000");
        assertThat(readDecimal(previewBody, "$.netConsumedAmount")).isEqualByComparingTo("12.5000");
        assertThat((String) JsonPath.read(previewBody, "$.refundKind")).isEqualTo("FAILURE_HOLD_REFUND");
        assertThat((String) JsonPath.read(previewBody, "$.traces[0].traceId")).isEqualTo(trace);

        String mismatchBody = "{\"bizType\":\"" + bizType + "\",\"bizId\":" + bizId
                + ",\"expectedAmount\":10.0000,\"reason\":\"Provider failed\",\"confirmed\":true}";
        mockMvc.perform(post(API_PATH + "/mgt/billing/failure-refunds").with(mgt.caller())
                        .contentType(MediaType.APPLICATION_JSON).content(mismatchBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BILLING_REFUND_AMOUNT_MISMATCH"));
        String unconfirmedBody = "{\"bizType\":\"" + bizType + "\",\"bizId\":" + bizId
                + ",\"expectedAmount\":12.5000,\"reason\":\"Provider failed\",\"confirmed\":false}";
        mockMvc.perform(post(API_PATH + "/mgt/billing/failure-refunds").with(mgt.caller())
                        .contentType(MediaType.APPLICATION_JSON).content(unconfirmedBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("confirmed"));

        String body = "{\"bizType\":\"" + bizType + "\",\"bizId\":" + bizId
                + ",\"expectedAmount\":12.5000,\"reason\":\"Provider failed\",\"confirmed\":true}";
        String resultBody = mockMvc.perform(post(API_PATH + "/mgt/billing/failure-refunds").with(mgt.caller())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(readDecimal(resultBody, "$.totalRefundedAmount")).isEqualByComparingTo("12.5000");
        assertThat((String) JsonPath.read(resultBody, "$.refunds[0].kind")).isEqualTo("FAILURE_HOLD_REFUND");
        assertThat((String) JsonPath.read(resultBody, "$.refunds[0].sourceTraceId")).isEqualTo(trace);
        assertThat((String) JsonPath.read(resultBody, "$.refunds[0].refundTraceId")).isEqualTo(trace);
        assertThat(readLong(resultBody, "$.refunds[0].operatorUserId")).isEqualTo(mgt.userId());
        assertThat(readDecimal(resultBody, "$.refunds[0].amount")).isEqualByComparingTo("12.5000");

        mockMvc.perform(get(API_PATH + "/billing/account").with(user.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableBalance").value(100.0))
                .andExpect(jsonPath("$.frozenBalance").value(0.0));
        String ledgerBody = mockMvc.perform(get(API_PATH + "/billing/ledger").with(user.caller()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat((String) JsonPath.read(ledgerBody, "$.items[0].changeType")).isEqualTo("REFUND");
        assertThat(readDecimal(ledgerBody, "$.items[0].amount")).isEqualByComparingTo("12.5000");
        assertThat((String) JsonPath.read(ledgerBody, "$.items[0].reason")).isEqualTo("Provider failed");
        assertThat(readLong(ledgerBody, "$.items[0].operatorUserId")).isEqualTo(mgt.userId());
        assertThat(readLong(ledgerBody, "$.items[0].bizId")).isEqualTo(bizId);
        assertThat(readDecimal(ledgerBody, "$.items[0].frozenBefore")).isEqualByComparingTo("12.5000");
        assertThat(readDecimal(ledgerBody, "$.items[0].frozenAfter")).isEqualByComparingTo("0.0000");
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from rh_billing_refund where source_trace_id = ? and kind = 'FAILURE_HOLD_REFUND'",
                Integer.class, trace)).isEqualTo(1);

        mockMvc.perform(post(API_PATH + "/mgt/billing/failure-refunds").with(mgt.caller())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BILLING_REFUND_NOT_ELIGIBLE"));
        mockMvc.perform(get(API_PATH + "/mgt/billing/failure-refunds/preview")
                        .with(mgt.caller()).param("bizType", bizType).param("bizId", Long.toString(bizId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligibleAmount").value(0.0));

        String traceBody = "{\"traceId\":\"" + trace + "\",\"expectedAmount\":12.5000,"
                + "\"reason\":\"Provider failed\",\"confirmed\":true}";
        mockMvc.perform(post(API_PATH + "/mgt/billing/failure-refunds").with(mgt.caller())
                        .contentType(MediaType.APPLICATION_JSON).content(traceBody))
                .andExpect(status().isConflict());

        Long bizId2 = 700002L;
        String trace2 = "refund-trace-2-" + shortId();
        billingService.reserve(user.userId(), bizId2, trace2, new BigDecimal("3.0000"), bizType);
        mockMvc.perform(get(API_PATH + "/mgt/billing/failure-refunds/preview")
                        .with(mgt.caller()).param("traceId", trace2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligibleAmount").value(3.0));
        String traceOnlyBody = "{\"traceId\":\"" + trace2 + "\",\"expectedAmount\":3.0000,"
                + "\"reason\":\"Provider failed\",\"confirmed\":true}";
        mockMvc.perform(post(API_PATH + "/mgt/billing/failure-refunds").with(mgt.caller())
                        .contentType(MediaType.APPLICATION_JSON).content(traceOnlyBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRefundedAmount").value(3.0));

        mockMvc.perform(get(API_PATH + "/mgt/billing/refunds").with(mgt.caller())
                        .param("userId", Long.toString(user.userId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].kind").value("FAILURE_HOLD_REFUND"));
        mockMvc.perform(get(API_PATH + "/mgt/billing/refunds").with(mgt.caller())
                        .param("bizType", bizType))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));

        mockMvc.perform(get(API_PATH + "/mgt/billing/failure-refunds/preview").with(mgt.caller())
                        .param("bizType", bizType))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BILLING_REFUND_TARGET_REQUIRED"));
        mockMvc.perform(get(API_PATH + "/mgt/billing/failure-refunds/preview").with(mgt.caller())
                        .param("bizType", "UNKNOWN_" + shortId()).param("bizId", "1"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BILLING_BUSINESS_NOT_FOUND"));
        TestActor managerOnly = createActor("billing-refund-manager-only", "billing:manage");
        mockMvc.perform(get(API_PATH + "/mgt/billing/failure-refunds/preview").with(managerOnly.caller())
                        .param("traceId", trace2))
                .andExpect(status().isForbidden());
    }

    @Test
    void textFailureRefundCreditsSettledChargeOnly() throws Exception {
        TestActor mgt = createActor("billing-text-refund-mgt", "billing:refund");
        TestActor user = createActor("billing-text-refund-user", "billing:read");
        fundAccount(user, "100.0000");
        String bizType = "ASSISTANT_RUN";
        long bizId = 800001L;
        String trace = "asst_" + shortId();
        billingService.reserve(user.userId(), bizId, trace, new BigDecimal("10.0000"), bizType);
        billingService.settle(
                user.userId(), bizId, trace, new BigDecimal("10.0000"), new BigDecimal("10.0000"), bizType);

        String previewBody = mockMvc.perform(get(API_PATH + "/mgt/billing/text-failure-refunds/preview")
                        .with(mgt.caller()).param("traceId", trace))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(readDecimal(previewBody, "$.eligibleAmount")).isEqualByComparingTo("10.0000");
        assertThat(readDecimal(previewBody, "$.netConsumedAmount")).isEqualByComparingTo("10.0000");
        assertThat(readDecimal(previewBody, "$.outstandingFrozenAmount")).isEqualByComparingTo("0.0000");
        assertThat(readDecimal(previewBody, "$.settledAmount")).isEqualByComparingTo("10.0000");
        assertThat((String) JsonPath.read(previewBody, "$.refundKind")).isEqualTo("TEXT_FAILURE_REFUND");

        mockMvc.perform(get(API_PATH + "/mgt/billing/failure-refunds/preview").with(mgt.caller())
                        .param("traceId", trace))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligibleAmount").value(0.0));
        String failureBody = "{\"traceId\":\"" + trace + "\",\"expectedAmount\":10.0000,"
                + "\"reason\":\"Text failed without usage\",\"confirmed\":true}";
        mockMvc.perform(post(API_PATH + "/mgt/billing/failure-refunds").with(mgt.caller())
                        .contentType(MediaType.APPLICATION_JSON).content(failureBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BILLING_REFUND_NOT_ELIGIBLE"));

        String textBody = "{\"traceId\":\"" + trace + "\",\"expectedAmount\":9.0000,"
                + "\"reason\":\"Text failed without usage\",\"confirmed\":true}";
        mockMvc.perform(post(API_PATH + "/mgt/billing/text-failure-refunds").with(mgt.caller())
                        .contentType(MediaType.APPLICATION_JSON).content(textBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BILLING_REFUND_AMOUNT_MISMATCH"));
        String textSuccess = "{\"traceId\":\"" + trace + "\",\"expectedAmount\":10.0000,"
                + "\"reason\":\"Text failed without usage\",\"confirmed\":true}";
        String resultBody = mockMvc.perform(post(API_PATH + "/mgt/billing/text-failure-refunds").with(mgt.caller())
                        .contentType(MediaType.APPLICATION_JSON).content(textSuccess))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(readDecimal(resultBody, "$.totalRefundedAmount")).isEqualByComparingTo("10.0000");
        assertThat((String) JsonPath.read(resultBody, "$.refunds[0].kind")).isEqualTo("TEXT_FAILURE_REFUND");

        mockMvc.perform(get(API_PATH + "/billing/account").with(user.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableBalance").value(100.0))
                .andExpect(jsonPath("$.frozenBalance").value(0.0));
        String ledgerBody = mockMvc.perform(get(API_PATH + "/billing/ledger").with(user.caller())
                        .param("changeType", "REFUND"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andReturn().getResponse().getContentAsString();
        assertThat(readDecimal(ledgerBody, "$.items[0].amount")).isEqualByComparingTo("10.0000");
        assertThat(readDecimal(ledgerBody, "$.items[0].availableBefore")).isEqualByComparingTo("90.0000");
        assertThat(readDecimal(ledgerBody, "$.items[0].availableAfter")).isEqualByComparingTo("100.0000");
        assertThat(readDecimal(ledgerBody, "$.items[0].frozenBefore")).isEqualByComparingTo("0.0000");
        assertThat(readDecimal(ledgerBody, "$.items[0].frozenAfter")).isEqualByComparingTo("0.0000");
        assertThat((String) JsonPath.read(ledgerBody, "$.items[0].reason"))
                .isEqualTo("Text failed without usage");
        assertThat(readLong(ledgerBody, "$.items[0].operatorUserId")).isEqualTo(mgt.userId());

        mockMvc.perform(get(API_PATH + "/mgt/billing/text-failure-refunds/preview")
                        .with(mgt.caller()).param("traceId", trace))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligibleAmount").value(0.0));
        mockMvc.perform(post(API_PATH + "/mgt/billing/text-failure-refunds").with(mgt.caller())
                        .contentType(MediaType.APPLICATION_JSON).content(textSuccess))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BILLING_REFUND_NOT_ELIGIBLE"));
        mockMvc.perform(get(API_PATH + "/mgt/billing/text-failure-refunds/preview")
                        .with(mgt.caller()).param("traceId", "missing-" + shortId()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BILLING_TRACE_NOT_FOUND"));
        TestActor reader = createActor("billing-text-refund-reader", "billing:read");
        mockMvc.perform(post(API_PATH + "/mgt/billing/text-failure-refunds").with(reader.caller())
                        .contentType(MediaType.APPLICATION_JSON).content(textSuccess))
                .andExpect(status().isForbidden());
    }

    @Test
    void failureRefundCoversOnlyOutstandingFrozenBudgetAcrossTraces() throws Exception {
        TestActor mgt = createActor("billing-refund-multi-mgt", "billing:refund");
        TestActor user = createActor("billing-refund-multi-user", "billing:read");
        fundAccount(user, "50.0000");
        String bizType = "BILLMULTI_" + shortId();
        long bizId = 900010L;
        String refundedTrace = "refunded-trace-" + shortId();
        billingService.reserve(user.userId(), bizId, refundedTrace, new BigDecimal("4.0000"), bizType);
        billingService.refund(user.userId(), bizId, refundedTrace, new BigDecimal("4.0000"), bizType);
        String openTrace = "open-trace-" + shortId();
        billingService.reserve(user.userId(), bizId, openTrace, new BigDecimal("6.0000"), bizType);

        String preview = mockMvc.perform(get(API_PATH + "/mgt/billing/failure-refunds/preview")
                        .with(mgt.caller()).param("bizType", bizType).param("bizId", Long.toString(bizId)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(readDecimal(preview, "$.eligibleAmount")).isEqualByComparingTo("6.0000");
        List<Map<String, Object>> traceViews = JsonPath.read(preview, "$.traces");
        assertThat(traceViews).hasSize(2);
        Map<String, Object> openView = traceViews.stream()
                .filter(trace -> openTrace.equals(trace.get("traceId")))
                .findFirst().orElseThrow();
        Map<String, Object> alreadyRefundedView = traceViews.stream()
                .filter(trace -> refundedTrace.equals(trace.get("traceId")))
                .findFirst().orElseThrow();
        assertThat(new BigDecimal(openView.get("eligibleAmount").toString())).isEqualByComparingTo("6.0000");
        assertThat(new BigDecimal(alreadyRefundedView.get("eligibleAmount").toString()))
                .isEqualByComparingTo("0.0000");
        String body = "{\"bizType\":\"" + bizType + "\",\"bizId\":" + bizId
                + ",\"expectedAmount\":6.0000,\"reason\":\"Refund remaining hold\",\"confirmed\":true}";
        String result = mockMvc.perform(post(API_PATH + "/mgt/billing/failure-refunds").with(mgt.caller())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(result, "$.refunds[*].sourceTraceId"))
                .containsExactly(openTrace);
        mockMvc.perform(get(API_PATH + "/billing/account").with(user.caller()))
                .andExpect(jsonPath("$.availableBalance").value(50.0))
                .andExpect(jsonPath("$.frozenBalance").value(0.0));
    }

    private void fundAccount(TestActor actor, String amount) throws Exception {
        mockMvc.perform(get(API_PATH + "/billing/account").with(actor.caller())).andExpect(status().isOk());
        int updated = jdbcTemplate.update(
                "update rh_billing_account set available_balance = ?, frozen_balance = 0 where user_id = ?",
                new BigDecimal(amount),
                actor.userId());
        assertThat(updated).isEqualTo(1);
    }

    private TestActor createActor(String prefix, String... permissions) throws Exception {
        String subject = prefix + "-" + UUID.randomUUID();
        boolean management = java.util.Arrays.stream(permissions)
                .anyMatch(permission -> java.util.Set.of(
                        "billing:manage", "billing:adjust", "billing:refund").contains(permission));
        RequestPostProcessor caller = management
                ? mgtAuth(subject, permissions)
                : auth(subject, permissions);
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        Number userId = JsonPath.read(me.getResponse().getContentAsString(), "$.id");
        return new TestActor(subject, userId.longValue(), caller);
    }

    private static String shortId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private static long readLong(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }

    private static BigDecimal readDecimal(String body, String path) {
        Object value = JsonPath.read(body, path);
        return new BigDecimal(value.toString());
    }

    private record TestActor(String subject, long userId, RequestPostProcessor caller) {
    }
}
