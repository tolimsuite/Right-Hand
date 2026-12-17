package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static com.righthand.server.TestAuth.mgtAuth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.billing.service.BillingAdjustmentOutcome;
import com.righthand.billing.service.BillingAdjustmentService;
import com.righthand.billing.service.BillingService;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import com.righthand.support.error.ConflictException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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
class BillingV2IntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private BillingService billingService;

    @Autowired
    private BillingAdjustmentService billingAdjustmentService;

    @Autowired
    private AiModelRepository modelRepository;

    @Autowired
    private ModelProviderRepository providerRepository;

    @Test
    void billingV2PermissionsAreSeededForUserAndMgtRoles() {
        assertPermissionId("billing:manage", 60L);
        assertPermissionId("billing:adjust", 61L);
        assertPermissionId("billing:refund", 62L);
        assertPermissionId("billing:quote", 63L);
        assertThat(permissionIdsForRole(1L)).containsExactly(63L);
        assertThat(permissionIdsForRole(2L)).containsExactlyInAnyOrder(60L, 61L, 62L, 63L);
    }

    @Test
    void quoteCalculatesAndPersistsWithEffectiveMultiplier() throws Exception {
        TestActor mgt = createActor("billing-quote-mgt", "billing:manage");
        TestActor user = createActor("billing-quote-user", "billing:quote", "billing:read");
        String capability = "Q" + shortId();
        ModelDefinition model = createModel(capability, "2.5000");
        Instant effectiveFrom = Instant.now().minusSeconds(3600);

        long capabilityRuleId = readLong(createMultiplier(mgt, multiplierBody(
                "CAPABILITY", capability, "1.5", effectiveFrom, null, null, null)).getResponse()
                .getContentAsString(), "$.id");
        long modelRuleId = readLong(createMultiplier(mgt, multiplierBody(
                "MODEL", model.modelCode(), "1.25", effectiveFrom, null, 200, null)).getResponse()
                .getContentAsString(), "$.id");

        MvcResult quoted = mockMvc.perform(post(API_PATH + "/billing/quote").with(user.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(quoteBody(model.modelCode(), capability, 3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.persisted").value(true))
                .andExpect(jsonPath("$.modelCode").value(model.modelCode()))
                .andExpect(jsonPath("$.capability").value(capability))
                .andExpect(jsonPath("$.quantity").value(3))
                .andExpect(jsonPath("$.multiplierRuleId").value((int) modelRuleId))
                .andExpect(jsonPath("$.breakdown.length()").value(2))
                .andReturn();
        String body = quoted.getResponse().getContentAsString();
        long quoteId = readLong(body, "$.id");
        assertThat(readLong(body, "$.userId")).isEqualTo(user.userId());
        assertThat(readDecimal(body, "$.unitCost")).isEqualByComparingTo("2.5000");
        assertThat(readDecimal(body, "$.multiplier")).isEqualByComparingTo("1.2500");
        assertThat(readDecimal(body, "$.unitPrice")).isEqualByComparingTo("3.1250");
        assertThat(readDecimal(body, "$.baseAmount")).isEqualByComparingTo("7.5000");
        assertThat(readDecimal(body, "$.multiplierAdjustment")).isEqualByComparingTo("1.8750");
        assertThat(readDecimal(body, "$.amount")).isEqualByComparingTo("9.3750");
        assertThat(readDecimal(body, "$.preHoldAmount")).isEqualByComparingTo("9.3750");
        assertThat(readDecimal(body, "$.breakdown[0].amount")).isEqualByComparingTo("7.5000");
        assertThat(readDecimal(body, "$.breakdown[1].amount")).isEqualByComparingTo("1.8750");
        assertThat(JsonPath.<Boolean>read(body, "$.free")).isFalse();

        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from rh_billing_quote where id = ? and user_id = ? and multiplier_rule_id = ?",
                Integer.class, quoteId, user.userId(), modelRuleId);
        assertThat(stored).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "select amount from rh_billing_quote where id = ?", BigDecimal.class, quoteId))
                .isEqualByComparingTo("9.3750");

        mockMvc.perform(get(API_PATH + "/billing/quotes").with(user.caller())
                        .param("modelCode", model.modelCode()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) quoteId));

        mockMvc.perform(delete(API_PATH + "/mgt/billing/multipliers/{id}", modelRuleId).with(mgt.caller()))
                .andExpect(status().isNoContent());
        String afterModelRuleDeleted = mockMvc.perform(post(API_PATH + "/billing/quote").with(user.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(quoteBody(model.modelCode(), capability, 1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.multiplierRuleId").value((int) capabilityRuleId))
                .andReturn().getResponse().getContentAsString();
        assertThat(readDecimal(afterModelRuleDeleted, "$.multiplier")).isEqualByComparingTo("1.5000");
        assertThat(readDecimal(afterModelRuleDeleted, "$.amount")).isEqualByComparingTo("3.7500");

        mockMvc.perform(delete(API_PATH + "/mgt/billing/multipliers/{id}", capabilityRuleId).with(mgt.caller()))
                .andExpect(status().isNoContent());
        String afterCapabilityRuleDeleted = mockMvc.perform(post(API_PATH + "/billing/quote").with(user.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(quoteBody(model.modelCode(), capability, 1)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(readDecimal(afterCapabilityRuleDeleted, "$.multiplier")).isEqualByComparingTo("1.0000");
        assertThat(readDecimal(afterCapabilityRuleDeleted, "$.amount")).isEqualByComparingTo("2.5000");
        assertThat((Object) JsonPath.read(afterCapabilityRuleDeleted, "$.multiplierRuleId")).isNull();
    }

    @Test
    void quoteRejectsInvalidRequestsAndRequiresQuotePermission() throws Exception {
        TestActor browser = createActor("billing-quote-bad", "billing:read");
        TestActor quoter = createActor("billing-quote-good", "billing:quote");
        String capability = "R" + shortId();
        ModelDefinition model = createModel(capability, "10.0000");

        mockMvc.perform(post(API_PATH + "/billing/quote").with(browser.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(quoteBody(model.modelCode(), capability, 1)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(post(API_PATH + "/billing/quote")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(quoteBody(model.modelCode(), capability, 1)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(post(API_PATH + "/billing/quote").with(quoter.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"capability\":\"" + capability + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("modelCode"));
        mockMvc.perform(post(API_PATH + "/billing/quote").with(quoter.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(quoteBody(model.modelCode(), capability, 0)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("quantity"));
        mockMvc.perform(post(API_PATH + "/billing/quote").with(quoter.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(quoteBody("missing-" + shortId(), capability, 1)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MODEL_NOT_FOUND"));
        mockMvc.perform(post(API_PATH + "/billing/quote").with(quoter.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(quoteBody(model.modelCode(), "OTHER", 1)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MODEL_NOT_FOUND"));
        mockMvc.perform(get(API_PATH + "/billing/quotes").with(browser.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(API_PATH + "/billing/quotes").with(quoter.caller()).param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE"));
    }

    @Test
    void mgtManagesMultipliersWithEffectiveRulePrecedence() throws Exception {
        TestActor mgt = createActor("billing-mult-mgt", "billing:manage");
        TestActor reader = createActor("billing-mult-reader", "billing:read");
        String capability = "M" + shortId();
        String modelCode = "model-" + shortId();
        Instant from = Instant.now().minusSeconds(3600);
        List<Long> createdIds = new ArrayList<>();
        try {
            long globalId = readLong(createMultiplier(mgt, multiplierBody(
                    "GLOBAL", "", "2.0", from, null, null, true)).getResponse().getContentAsString(), "$.id");
            createdIds.add(globalId);
            long capabilityId = readLong(createMultiplier(mgt, multiplierBody(
                    "CAPABILITY", capability, "1.5", from, null, null, null)).getResponse().getContentAsString(), "$.id");
            createdIds.add(capabilityId);
            long modelRuleId = readLong(createMultiplier(mgt, multiplierBody(
                    "MODEL", modelCode, "1.25", from, null, 200, null)).getResponse().getContentAsString(), "$.id");
            createdIds.add(modelRuleId);

            String effective = mockMvc.perform(get(API_PATH + "/mgt/billing/multipliers/effective")
                            .with(mgt.caller())
                            .param("modelCode", modelCode)
                            .param("capability", capability))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertThat(readDecimal(effective, "$.multiplier")).isEqualByComparingTo("1.2500");
            assertThat(readLong(effective, "$.ruleId")).isEqualTo(modelRuleId);
            assertThat((String) JsonPath.read(effective, "$.scopeType")).isEqualTo("MODEL");

            mockMvc.perform(get(API_PATH + "/mgt/billing/multipliers").with(mgt.caller())
                            .param("scopeType", "MODEL").param("scopeValue", modelCode))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.total").value(1))
                    .andExpect(jsonPath("$.items[0].id").value((int) modelRuleId));
            mockMvc.perform(get(API_PATH + "/mgt/billing/multipliers/{id}", modelRuleId).with(mgt.caller()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.multiplier").value(1.25))
                    .andExpect(jsonPath("$.effectiveNow").value(true));

            mockMvc.perform(put(API_PATH + "/mgt/billing/multipliers/{id}", modelRuleId).with(mgt.caller())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(multiplierBody("MODEL", modelCode, "1.75", from, null, 200, null)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.multiplier").value(1.75));
            mockMvc.perform(get(API_PATH + "/mgt/billing/multipliers").with(mgt.caller())
                            .param("scopeType", "MODEL").param("scopeValue", modelCode))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[0].multiplier").value(1.75));

            mockMvc.perform(post(API_PATH + "/mgt/billing/multipliers").with(mgt.caller())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(multiplierBody("MODEL", modelCode, "1.25", from, null, 200, null)))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("BILLING_MULTIPLIER_CONFLICT"));
            mockMvc.perform(post(API_PATH + "/mgt/billing/multipliers").with(mgt.caller())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(multiplierBody("BOGUS", modelCode, "1.25", from, null, null, null)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_MULTIPLIER_SCOPE"));
            mockMvc.perform(post(API_PATH + "/mgt/billing/multipliers").with(mgt.caller())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(multiplierBody("MODEL", modelCode, "1.25", from, from.minusSeconds(1), null, null)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_MULTIPLIER_WINDOW"));
            mockMvc.perform(post(API_PATH + "/mgt/billing/multipliers").with(mgt.caller())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(multiplierBody("GLOBAL", "not-empty", "1.25", from, null, null, null)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_MULTIPLIER_SCOPE"));
            mockMvc.perform(post(API_PATH + "/mgt/billing/multipliers").with(mgt.caller())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(multiplierBody("MODEL", modelCode, "0", from, null, null, null)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
            mockMvc.perform(get(API_PATH + "/mgt/billing/multipliers").with(reader.caller()))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));

            mockMvc.perform(put(API_PATH + "/mgt/billing/multipliers/{id}", modelRuleId).with(mgt.caller())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(multiplierBody("MODEL", modelCode, "1.75", from, null, 200, false)))
                    .andExpect(status().isOk());
            String effectiveAfterDisable = mockMvc.perform(get(API_PATH + "/mgt/billing/multipliers/effective")
                            .with(mgt.caller())
                            .param("modelCode", modelCode)
                            .param("capability", capability))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertThat(readDecimal(effectiveAfterDisable, "$.multiplier")).isEqualByComparingTo("1.5000");
            assertThat(readLong(effectiveAfterDisable, "$.ruleId")).isEqualTo(capabilityId);

            mockMvc.perform(delete(API_PATH + "/mgt/billing/multipliers/{id}", modelRuleId).with(mgt.caller()))
                    .andExpect(status().isNoContent());
            mockMvc.perform(get(API_PATH + "/mgt/billing/multipliers/{id}", modelRuleId).with(mgt.caller()))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("BILLING_MULTIPLIER_NOT_FOUND"));

            Instant futureStart = Instant.now().plusSeconds(3600);
            long futureId = readLong(createMultiplier(mgt, multiplierBody(
                    "MODEL", modelCode, "9.0", futureStart, null, null, null)).getResponse().getContentAsString(), "$.id");
            createdIds.add(futureId);
            String effectiveNow = mockMvc.perform(get(API_PATH + "/mgt/billing/multipliers/effective")
                            .with(mgt.caller())
                            .param("modelCode", modelCode)
                            .param("capability", capability))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertThat(readDecimal(effectiveNow, "$.multiplier")).isEqualByComparingTo("1.5000");
            String effectiveFuture = mockMvc.perform(get(API_PATH + "/mgt/billing/multipliers/effective")
                            .with(mgt.caller())
                            .param("modelCode", modelCode)
                            .param("capability", capability)
                            .param("at", futureStart.plusSeconds(60).toString()))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertThat(readDecimal(effectiveFuture, "$.multiplier")).isEqualByComparingTo("9.0000");
            assertThat(readLong(effectiveFuture, "$.ruleId")).isEqualTo(futureId);

            mockMvc.perform(delete(API_PATH + "/mgt/billing/multipliers/{id}", futureId).with(mgt.caller()))
                    .andExpect(status().isNoContent());
            mockMvc.perform(delete(API_PATH + "/mgt/billing/multipliers/{id}", capabilityId).with(mgt.caller()))
                    .andExpect(status().isNoContent());
            String effectiveGlobal = mockMvc.perform(get(API_PATH + "/mgt/billing/multipliers/effective")
                            .with(mgt.caller())
                            .param("modelCode", modelCode)
                            .param("capability", capability))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertThat(readDecimal(effectiveGlobal, "$.multiplier")).isEqualByComparingTo("2.0000");
            assertThat(readLong(effectiveGlobal, "$.ruleId")).isEqualTo(globalId);
            mockMvc.perform(delete(API_PATH + "/mgt/billing/multipliers/{id}", globalId).with(mgt.caller()))
                    .andExpect(status().isNoContent());
            String effectiveDefault = mockMvc.perform(get(API_PATH + "/mgt/billing/multipliers/effective")
                            .with(mgt.caller())
                            .param("modelCode", modelCode)
                            .param("capability", capability))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertThat(readDecimal(effectiveDefault, "$.multiplier")).isEqualByComparingTo("1.0000");
            assertThat((Object) JsonPath.read(effectiveDefault, "$.ruleId")).isNull();
            assertThat((String) JsonPath.read(effectiveDefault, "$.scopeType")).isEqualTo("DEFAULT");
        } finally {
            for (Long id : createdIds) {
                jdbcTemplate.update("delete from rh_billing_price_multiplier where id = ?", id);
            }
        }
    }

    @Test
    void mgtBillingPreviewCalculatesWithoutPersistingAndHonorsOverrides() throws Exception {
        TestActor mgt = createActor("billing-preview-mgt", "billing:manage");
        TestActor reader = createActor("billing-preview-reader", "billing:read");
        String capability = "P" + shortId();
        ModelDefinition model = createModel(capability, "5.5000");
        Integer beforeQuotes = jdbcTemplate.queryForObject(
                "select count(*) from rh_billing_quote where user_id = ?", Integer.class, mgt.userId());

        String previewBody = mockMvc.perform(post(API_PATH + "/mgt/billing/preview").with(mgt.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(quoteBody(model.modelCode(), capability, 2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.persisted").value(false))
                .andReturn().getResponse().getContentAsString();
        assertThat((Object) JsonPath.read(previewBody, "$.id")).isNull();
        assertThat(readDecimal(previewBody, "$.amount")).isEqualByComparingTo("11.0000");
        assertThat(readDecimal(previewBody, "$.multiplier")).isEqualByComparingTo("1.0000");
        assertThat(readDecimal(previewBody, "$.preHoldAmount")).isEqualByComparingTo("11.0000");
        assertThat(readDecimal(previewBody, "$.unitCost")).isEqualByComparingTo("5.5000");

        String overrideBody = mockMvc.perform(post(API_PATH + "/mgt/billing/preview").with(mgt.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"modelCode\":\"" + model.modelCode() + "\",\"capability\":\""
                                + capability + "\",\"quantity\":3,\"unitCostOverride\":9.0000}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(readDecimal(overrideBody, "$.amount")).isEqualByComparingTo("27.0000");
        assertThat(readDecimal(overrideBody, "$.unitCost")).isEqualByComparingTo("9.0000");

        String multiplierBody = mockMvc.perform(post(API_PATH + "/mgt/billing/preview").with(mgt.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"modelCode\":\"" + model.modelCode() + "\",\"capability\":\""
                                + capability + "\",\"quantity\":3,\"multiplierOverride\":2.0}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(readDecimal(multiplierBody, "$.amount")).isEqualByComparingTo("33.0000");
        assertThat(readDecimal(multiplierBody, "$.multiplier")).isEqualByComparingTo("2.0000");

        Integer afterQuotes = jdbcTemplate.queryForObject(
                "select count(*) from rh_billing_quote where user_id = ?", Integer.class, mgt.userId());
        assertThat(afterQuotes).isEqualTo(beforeQuotes);

        Instant futureStart = Instant.now().plusSeconds(3600);
        long ruleId = readLong(createMultiplier(mgt, multiplierBody(
                "MODEL", model.modelCode(), "2.0", futureStart, null, null, null)).getResponse()
                .getContentAsString(), "$.id");
        try {
            String beforeRule = mockMvc.perform(post(API_PATH + "/mgt/billing/preview").with(mgt.caller())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(quoteBody(model.modelCode(), capability, 2)))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertThat(readDecimal(beforeRule, "$.amount")).isEqualByComparingTo("11.0000");
            String atRule = mockMvc.perform(post(API_PATH + "/mgt/billing/preview").with(mgt.caller())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"modelCode\":\"" + model.modelCode() + "\",\"capability\":\""
                                    + capability + "\",\"quantity\":2,\"effectiveAt\":\""
                                    + futureStart.plusSeconds(60) + "\"}"))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertThat(readDecimal(atRule, "$.amount")).isEqualByComparingTo("22.0000");
            assertThat(readLong(atRule, "$.multiplierRuleId")).isEqualTo(ruleId);
        } finally {
            jdbcTemplate.update("delete from rh_billing_price_multiplier where id = ?", ruleId);
        }

        mockMvc.perform(post(API_PATH + "/mgt/billing/preview").with(mgt.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"capability\":\"" + capability + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("modelCode"));
        mockMvc.perform(post(API_PATH + "/mgt/billing/preview").with(mgt.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"modelCode\":\"" + model.modelCode() + "\",\"unitCostOverride\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mockMvc.perform(post(API_PATH + "/mgt/billing/preview").with(reader.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(quoteBody(model.modelCode(), capability, 1)))
                .andExpect(status().isForbidden());
    }

    @Test
    void ledgerSupportsBizTypeChangeTypeAndTimeRangeFilters() throws Exception {
        TestActor user = createActor("billing-ledger-filter", "billing:read");
        mockMvc.perform(get(API_PATH + "/billing/account").with(user.caller())).andExpect(status().isOk());
        jdbcTemplate.update(
                "update rh_billing_account set available_balance = ?, frozen_balance = 0 where user_id = ?",
                new BigDecimal("100.0000"),
                user.userId());
        Instant before = Instant.now().minusSeconds(5);
        String bizType = "LEDGER_" + shortId();
        String traceId = "ledger-trace-" + shortId();
        billingService.reserve(user.userId(), 101L, traceId, new BigDecimal("10.0000"), bizType);
        billingService.settle(user.userId(), 101L, traceId, new BigDecimal("10.0000"), new BigDecimal("7.0000"), bizType);
        Instant after = Instant.now().plusSeconds(5);

        mockMvc.perform(get(API_PATH + "/billing/ledger").with(user.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].userId").value((int) user.userId()))
                .andExpect(jsonPath("$.items[0].traceId").value(traceId))
                .andExpect(jsonPath("$.items[0].changeType").value("SETTLE"));
        mockMvc.perform(get(API_PATH + "/billing/ledger").with(user.caller()).param("bizType", bizType))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));
        mockMvc.perform(get(API_PATH + "/billing/ledger").with(user.caller())
                        .param("bizType", bizType).param("changeType", "FREEZE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].amount").value(10.0));
        mockMvc.perform(get(API_PATH + "/billing/ledger").with(user.caller()).param("changeType", "SETTLE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].amount").value(7.0));
        mockMvc.perform(get(API_PATH + "/billing/ledger").with(user.caller())
                        .param("from", before.toString()).param("to", after.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));
        mockMvc.perform(get(API_PATH + "/billing/ledger").with(user.caller()).param("to", before.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        mockMvc.perform(get(API_PATH + "/billing/ledger").with(user.caller())
                        .param("from", after.toString()).param("to", before.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TIME_RANGE"));
        mockMvc.perform(get(API_PATH + "/billing/ledger").with(user.caller())
                        .param("page", "0").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.total").value(2));
        mockMvc.perform(get(API_PATH + "/billing/ledger").with(user.caller())
                        .param("page", "1").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].changeType").value("FREEZE"));
        mockMvc.perform(get(API_PATH + "/billing/ledger").with(user.caller()).param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE"));
        mockMvc.perform(get(API_PATH + "/billing/ledger").with(user.caller()).param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));

        mockMvc.perform(get(API_PATH + "/billing/ledger").with(user.caller())
                        .param("bizType", "UNKNOWN_" + shortId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void mgtAccountsDetailSummaryAndBalanceLogs() throws Exception {
        TestActor mgt = createActor("billing-accounts-mgt", "billing:manage", "billing:adjust");
        TestActor user = createActor("billing-accounts-user", "billing:read");
        String beforeSummaryBody = mockMvc.perform(get(API_PATH + "/mgt/billing/summary").with(mgt.caller()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long beforeCount = readLong(beforeSummaryBody, "$.accountCount");
        BigDecimal beforeAvailable = readDecimal(beforeSummaryBody, "$.totalAvailableBalance");
        BigDecimal beforeFrozen = readDecimal(beforeSummaryBody, "$.totalFrozenBalance");

        mockMvc.perform(get(API_PATH + "/billing/account").with(user.caller())).andExpect(status().isOk());
        MvcResult adjustment = mockMvc.perform(post(API_PATH + "/mgt/billing/adjustments").with(mgt.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":" + user.userId()
                                + ",\"direction\":\"ADD\",\"amount\":25.0000,\"reason\":\"Account detail seed\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long adjustmentId = readLong(adjustment.getResponse().getContentAsString(), "$.id");

        String afterSummaryBody = mockMvc.perform(get(API_PATH + "/mgt/billing/summary").with(mgt.caller()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(readLong(afterSummaryBody, "$.accountCount")).isEqualTo(beforeCount + 1);
        assertThat(readDecimal(afterSummaryBody, "$.totalAvailableBalance"))
                .isEqualByComparingTo(beforeAvailable.add(new BigDecimal("25.0000")));
        assertThat(readDecimal(afterSummaryBody, "$.totalFrozenBalance")).isEqualByComparingTo(beforeFrozen);
        assertThat(readDecimal(afterSummaryBody, "$.totalBalance")).isEqualByComparingTo(
                readDecimal(afterSummaryBody, "$.totalAvailableBalance")
                        .add(readDecimal(afterSummaryBody, "$.totalFrozenBalance")));

        mockMvc.perform(get(API_PATH + "/mgt/billing/accounts").with(mgt.caller())
                        .param("userId", Long.toString(user.userId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].userId").value((int) user.userId()))
                .andExpect(jsonPath("$.items[0].availableBalance").value(25.0))
                .andExpect(jsonPath("$.items[0].frozenBalance").value(0.0))
                .andExpect(jsonPath("$.items[0].totalBalance").value(25.0));
        mockMvc.perform(get(API_PATH + "/mgt/billing/accounts/{userId}", user.userId()).with(mgt.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.account.userId").value((int) user.userId()))
                .andExpect(jsonPath("$.ledgerEntryCount").value(1))
                .andExpect(jsonPath("$.adjustmentCount").value(1))
                .andExpect(jsonPath("$.quoteCount").value(0))
                .andExpect(jsonPath("$.refundCount").value(0))
                .andExpect(jsonPath("$.adjustedAmount").value(25.0))
                .andExpect(jsonPath("$.netConsumedAmount").value(-25.0))
                .andExpect(jsonPath("$.firstLedgerAt").isNotEmpty());
        mockMvc.perform(get(API_PATH + "/mgt/billing/accounts/{userId}", 999999999L).with(mgt.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BILLING_ACCOUNT_NOT_FOUND"));

        mockMvc.perform(get(API_PATH + "/mgt/billing/balance-logs").with(mgt.caller())
                        .param("userId", Long.toString(user.userId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].changeType").value("ADJUST"))
                .andExpect(jsonPath("$.items[0].reason").value("Account detail seed"))
                .andExpect(jsonPath("$.items[0].operatorUserId").value((int) mgt.userId()))
                .andExpect(jsonPath("$.items[0].bizType").value("MGT_ADJUSTMENT"))
                .andExpect(jsonPath("$.items[0].bizId").value((int) adjustmentId));
        mockMvc.perform(get(API_PATH + "/mgt/billing/balance-logs").with(mgt.caller())
                        .param("userId", Long.toString(user.userId())).param("changeType", "SETTLE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        mockMvc.perform(get(API_PATH + "/mgt/billing/accounts").with(user.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(API_PATH + "/mgt/billing/summary").with(user.caller()))
                .andExpect(status().isForbidden());
    }

    @Test
    void mgtAdjustmentsWriteAuditedLedgerAndAreIdempotent() throws Exception {
        TestActor mgt = createActor("billing-adjust-mgt", "billing:adjust");
        TestActor target = createActor("billing-adjust-target", "billing:read");
        String key = "adjust-" + UUID.randomUUID();
        String addBody = "{\"userId\":" + target.userId()
                + ",\"direction\":\"ADD\",\"amount\":50.0000,\"reason\":\"Welcome credit\""
                + ",\"idempotencyKey\":\"" + key + "\"}";

        MvcResult created = mockMvc.perform(post(API_PATH + "/mgt/billing/adjustments").with(mgt.caller())
                        .contentType(MediaType.APPLICATION_JSON).content(addBody))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.direction").value("ADD"))
                .andExpect(jsonPath("$.amount").value(50.0))
                .andExpect(jsonPath("$.reason").value("Welcome credit"))
                .andExpect(jsonPath("$.operatorUserId").value((int) mgt.userId()))
                .andExpect(jsonPath("$.idempotencyKey").value(key))
                .andExpect(jsonPath("$.availableBefore").value(0.0))
                .andExpect(jsonPath("$.availableAfter").value(50.0))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andReturn();
        String createdBody = created.getResponse().getContentAsString();
        long adjustmentId = readLong(createdBody, "$.id");
        assertThat(created.getResponse().getHeader("Location"))
                .endsWith(API_PATH + "/mgt/billing/adjustments/" + adjustmentId);

        mockMvc.perform(get(API_PATH + "/billing/account").with(target.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableBalance").value(50.0))
                .andExpect(jsonPath("$.frozenBalance").value(0.0));
        mockMvc.perform(get(API_PATH + "/billing/ledger").with(target.caller()).param("changeType", "ADJUST"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].reason").value("Welcome credit"))
                .andExpect(jsonPath("$.items[0].operatorUserId").value((int) mgt.userId()))
                .andExpect(jsonPath("$.items[0].bizType").value("MGT_ADJUSTMENT"))
                .andExpect(jsonPath("$.items[0].bizId").value((int) adjustmentId));

        MvcResult replayed = mockMvc.perform(post(API_PATH + "/mgt/billing/adjustments").with(mgt.caller())
                        .contentType(MediaType.APPLICATION_JSON).content(addBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) adjustmentId))
                .andReturn();
        assertThat(replayed.getResponse().getHeader("Location")).isNull();
        mockMvc.perform(get(API_PATH + "/billing/ledger").with(target.caller()).param("changeType", "ADJUST"))
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(post(API_PATH + "/mgt/billing/adjustments").with(mgt.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addBody.replace("50.0000", "51.0000")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BILLING_ADJUSTMENT_IDEMPOTENCY_CONFLICT"));

        mockMvc.perform(post(API_PATH + "/mgt/billing/adjustments").with(mgt.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":" + target.userId()
                                + ",\"direction\":\"DEDUCT\",\"amount\":20.0000,\"reason\":\"Correction\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.availableBefore").value(50.0))
                .andExpect(jsonPath("$.availableAfter").value(30.0));
        mockMvc.perform(post(API_PATH + "/mgt/billing/adjustments").with(mgt.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":" + target.userId()
                                + ",\"direction\":\"DEDUCT\",\"amount\":31.0000,\"reason\":\"Too much\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_BALANCE"));
        mockMvc.perform(get(API_PATH + "/billing/account").with(target.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableBalance").value(30.0));

        mockMvc.perform(post(API_PATH + "/mgt/billing/adjustments").with(mgt.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":" + target.userId()
                                + ",\"direction\":\"CREDIT\",\"amount\":1.0,\"reason\":\"Bad\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ADJUSTMENT_DIRECTION"));
        mockMvc.perform(post(API_PATH + "/mgt/billing/adjustments").with(mgt.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":" + target.userId()
                                + ",\"direction\":\"ADD\",\"amount\":1.0,\"reason\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mockMvc.perform(post(API_PATH + "/mgt/billing/adjustments").with(mgt.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":999999999,\"direction\":\"ADD\",\"amount\":1.0,"
                                + "\"reason\":\"Unknown user\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BILLING_USER_NOT_FOUND"));

        mockMvc.perform(get(API_PATH + "/mgt/billing/adjustments").with(mgt.caller())
                        .param("userId", Long.toString(target.userId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));
        mockMvc.perform(get(API_PATH + "/mgt/billing/adjustments/{id}", adjustmentId).with(mgt.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) adjustmentId))
                .andExpect(jsonPath("$.reason").value("Welcome credit"));
        mockMvc.perform(get(API_PATH + "/mgt/billing/adjustments/{id}", 999999999L).with(mgt.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BILLING_ADJUSTMENT_NOT_FOUND"));
        TestActor managerOnly = createActor("billing-adjust-manager-only", "billing:manage");
        mockMvc.perform(post(API_PATH + "/mgt/billing/adjustments").with(managerOnly.caller())
                        .contentType(MediaType.APPLICATION_JSON).content(addBody))
                .andExpect(status().isForbidden());
    }

    @Test
    void concurrentDeductionsNeverOverdrawTheAccount() throws Exception {
        TestActor operator = createActor("billing-concurrency-operator", "billing:adjust");
        TestActor user = createActor("billing-concurrency-user", "billing:read");
        mockMvc.perform(get(API_PATH + "/billing/account").with(user.caller())).andExpect(status().isOk());
        billingAdjustmentService.adjust(
                operator.userId(), user.userId(), "ADD", new BigDecimal("100.0000"), "Seed", "seed-" + shortId());

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<BillingAdjustmentOutcome>> futures = new ArrayList<>();
        int successes = 0;
        int conflicts = 0;
        try {
            for (int index = 0; index < 2; index++) {
                int taskIndex = index;
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return billingAdjustmentService.adjust(
                            operator.userId(),
                            user.userId(),
                            "DEDUCT",
                            new BigDecimal("70.0000"),
                            "Concurrent deduction " + taskIndex,
                            null);
                }));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            for (Future<BillingAdjustmentOutcome> future : futures) {
                try {
                    future.get(15, TimeUnit.SECONDS);
                    successes++;
                } catch (ExecutionException exception) {
                    assertThat(exception.getCause()).isInstanceOf(ConflictException.class);
                    conflicts++;
                }
            }
        } finally {
            executor.shutdownNow();
        }
        assertThat(successes).isEqualTo(1);
        assertThat(conflicts).isEqualTo(1);
        BigDecimal available = jdbcTemplate.queryForObject(
                "select available_balance from rh_billing_account where user_id = ?",
                BigDecimal.class,
                user.userId());
        assertThat(available).isEqualByComparingTo("30.0000");
        Integer deductions = jdbcTemplate.queryForObject(
                "select count(*) from rh_billing_adjustment where user_id = ? and direction = 'DEDUCT'",
                Integer.class, user.userId());
        assertThat(deductions).isEqualTo(1);
    }

    @Test
    void creditConsumeAggregatesLedgersWithFiltersAndPaging() throws Exception {
        TestActor user = createActor("billing-consume-user", "billing:read");
        TestActor quoteOnly = createActor("billing-consume-quote-only", "billing:quote");
        mockMvc.perform(get(API_PATH + "/billing/account").with(user.caller())).andExpect(status().isOk());
        jdbcTemplate.update(
                "update rh_billing_account set available_balance = ?, frozen_balance = 0 where user_id = ?",
                new BigDecimal("100.0000"),
                user.userId());
        Instant before = Instant.now().minusSeconds(5);
        String bizType = "CONSUME_" + shortId();
        long firstBizId = 900001L;
        long secondBizId = 900002L;
        String firstTrace = "consume-trace-" + shortId();
        String secondTrace = "consume-trace-" + shortId();
        billingService.reserve(user.userId(), firstBizId, firstTrace, new BigDecimal("10.0000"), bizType);
        billingService.settle(
                user.userId(), firstBizId, firstTrace, new BigDecimal("10.0000"), new BigDecimal("7.0000"), bizType);
        billingService.reserve(user.userId(), secondBizId, secondTrace, new BigDecimal("5.0000"), bizType);
        billingService.refund(user.userId(), secondBizId, secondTrace, new BigDecimal("5.0000"), bizType);
        Instant after = Instant.now().plusSeconds(5);

        String body = mockMvc.perform(get(API_PATH + "/billing/credit-consume").with(user.caller())
                        .param("bizType", bizType))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.page").value(0))
                .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> items = JsonPath.read(body, "$.items");
        Map<String, Object> first = findByBizId(items, firstBizId);
        Map<String, Object> second = findByBizId(items, secondBizId);
        assertThat(decimalValue(first.get("frozenAmount"))).isEqualByComparingTo("10.0000");
        assertThat(decimalValue(first.get("settledAmount"))).isEqualByComparingTo("7.0000");
        assertThat(decimalValue(first.get("refundedAmount"))).isEqualByComparingTo("0.0000");
        assertThat(decimalValue(first.get("netConsumedAmount"))).isEqualByComparingTo("7.0000");
        assertThat(decimalValue(first.get("netChangeAmount"))).isEqualByComparingTo("-7.0000");
        assertThat(numberValue(first.get("entryCount"))).isEqualTo(2);
        assertThat((String) first.get("latestTraceId")).isEqualTo(firstTrace);
        assertThat(decimalValue(second.get("refundedAmount"))).isEqualByComparingTo("5.0000");
        assertThat(decimalValue(second.get("netConsumedAmount"))).isEqualByComparingTo("0.0000");
        assertThat(numberValue(second.get("entryCount"))).isEqualTo(2);
        assertThat((List<String>) second.get("traceIds")).containsExactly(secondTrace);

        mockMvc.perform(get(API_PATH + "/billing/credit-consume").with(user.caller())
                        .param("bizType", bizType)
                        .param("from", before.toString())
                        .param("to", after.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));
        mockMvc.perform(get(API_PATH + "/billing/credit-consume").with(user.caller())
                        .param("bizType", bizType).param("to", before.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        mockMvc.perform(get(API_PATH + "/billing/credit-consume").with(user.caller())
                        .param("from", after.toString()).param("to", before.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TIME_RANGE"));
        mockMvc.perform(get(API_PATH + "/billing/credit-consume").with(user.caller())
                        .param("bizType", bizType).param("page", "0").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items.length()").value(1));
        mockMvc.perform(get(API_PATH + "/billing/credit-consume").with(user.caller())
                        .param("bizType", bizType).param("page", "1").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items.length()").value(1));
        mockMvc.perform(get(API_PATH + "/billing/credit-consume").with(user.caller()).param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));

        mockMvc.perform(get(API_PATH + "/billing/credit-consume").with(quoteOnly.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    private void assertPermissionId(String code, long expectedId) {
        Long actual = jdbcTemplate.queryForObject(
                "select id from rh_identity_permission where code = ?", Long.class, code);
        assertThat(actual).isEqualTo(expectedId);
    }

    private List<Long> permissionIdsForRole(long roleId) {
        return jdbcTemplate.queryForList(
                "select permission_id from rh_identity_role_permission where role_id = ? and permission_id between 60 and 69 order by permission_id",
                Long.class,
                roleId);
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

    private ModelDefinition createModel(String capability, String unitCost) {
        Instant now = Instant.now();
        String suffix = shortId();
        ModelProviderEntity provider = providerRepository.save(new ModelProviderEntity(
                "provider-" + suffix,
                "Billing v2 test provider",
                "billing-test",
                "http://provider.invalid",
                null,
                true,
                now));
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                provider.getId().longValue(),
                "billing-model-" + suffix,
                "Billing v2 test model",
                capability,
                new BigDecimal(unitCost),
                true,
                now));
        return new ModelDefinition(model.getModelCode());
    }

    private MvcResult createMultiplier(TestActor mgt, String body) throws Exception {
        return mockMvc.perform(post(API_PATH + "/mgt/billing/multipliers")
                        .with(mgt.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andReturn();
    }

    private static String multiplierBody(
            String scopeType, String scopeValue, String multiplier, Instant effectiveFrom,
            Instant effectiveTo, Integer priority, Boolean enabled) {
        StringBuilder json = new StringBuilder("{\"scopeType\":\"");
        json.append(scopeType).append("\",");
        json.append("\"scopeValue\":\"").append(scopeValue).append("\",");
        json.append("\"multiplier\":").append(multiplier);
        if (effectiveFrom != null) {
            json.append(",\"effectiveFrom\":\"").append(effectiveFrom).append("\"");
        }
        if (effectiveTo != null) {
            json.append(",\"effectiveTo\":\"").append(effectiveTo).append("\"");
        }
        if (priority != null) {
            json.append(",\"priority\":").append(priority);
        }
        if (enabled != null) {
            json.append(",\"enabled\":").append(enabled);
        }
        json.append("}");
        return json.toString();
    }

    private static String quoteBody(String modelCode, String capability, int quantity) {
        return "{\"modelCode\":\"" + modelCode + "\",\"capability\":\"" + capability
                + "\",\"quantity\":" + quantity + "}";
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

    private static Map<String, Object> findByBizId(List<Map<String, Object>> items, long bizId) {
        return items.stream()
                .filter(item -> ((Number) item.get("bizId")).longValue() == bizId)
                .findFirst()
                .orElseThrow();
    }

    private static BigDecimal decimalValue(Object value) {
        return new BigDecimal(value.toString());
    }

    private static long numberValue(Object value) {
        return ((Number) value).longValue();
    }

    private record TestActor(String subject, long userId, RequestPostProcessor caller) {
    }

    private record ModelDefinition(String modelCode) {
    }
}
