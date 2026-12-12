package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.domain.billing.BillingGateway;
import cn.tolim.righthand.ops.LedgerState;
import cn.tolim.righthand.ops.OpsErrorCode;
import cn.tolim.righthand.ops.TaskLedger;
import cn.tolim.righthand.ops.TaskLedgerQuery;
import cn.tolim.righthand.ops.pricing.PriceRule;
import cn.tolim.righthand.ops.pricing.PricingCapability;
import cn.tolim.righthand.ops.pricing.PricingEngine;
import cn.tolim.righthand.ops.pricing.PricingMetric;
import cn.tolim.righthand.ops.pricing.PricingRules;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BillingControllerTest {

    private final StubBillingGateway billing = new StubBillingGateway();
    private final StubTaskLedgerQuery ledgerQuery = new StubTaskLedgerQuery();
    private final PricingEngine pricingEngine = new PricingEngine(new PricingRules(List.of(
            new PriceRule(PricingCapability.IMAGE, PricingMetric.IMAGE_GENERATION, null, null,
                    Money.of("0.10", "USD")),
            new PriceRule(PricingCapability.IMAGE, PricingMetric.IMAGE_GENERATION, "2K", null,
                    Money.of("0.40", "USD")),
            new PriceRule(PricingCapability.VIDEO, PricingMetric.VIDEO_SECOND, null, null,
                    Money.of("0.25", "USD")),
            new PriceRule(PricingCapability.VIDEO, PricingMetric.VIDEO_SECOND, null, "pro",
                    Money.of("0.75", "USD")),
            new PriceRule(PricingCapability.LLM, PricingMetric.LLM_1K_INPUT, null, null,
                    Money.of("0.03", "USD")),
            new PriceRule(PricingCapability.LLM, PricingMetric.LLM_1K_OUTPUT, null, null,
                    Money.of("0.06", "USD")))));
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new BillingController(billing, ledgerQuery, pricingEngine))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void balanceReturnsTheWalletAmountAndCurrency() throws Exception {
        billing.balance = Money.of("12.34", "USD");

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/billing/balance"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value("12.34"))
                .andExpect(jsonPath("$.currency").value("USD"));
    }

    @Test
    void balanceOfAnUnknownWalletReturns404() throws Exception {
        billing.balanceFailure = new BizException(OpsErrorCode.WALLET_NOT_FOUND, "wallet-1");

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/billing/balance"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("OPS_6000"));
    }

    @Test
    void creditReturnsTheUpdatedBalanceAndForwardsTheReference() throws Exception {
        billing.balance = Money.of("30.00", "CNY");

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/billing/credit")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"amount":"20.00","currency":"CNY","reference":"top-up-1"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value("30.00"))
                .andExpect(jsonPath("$.currency").value("CNY"));

        assertEquals(List.of("top-up-1"), billing.creditedReferences);
        assertEquals(Money.of("20.00", "CNY"), billing.creditedAmounts.get(0));
    }

    @Test
    void creditRejectsAMalformedAmount() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/billing/credit")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"amount":"-20","currency":"CNY","reference":"top-up-1"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertEquals(List.of(), billing.creditedReferences);
    }

    @Test
    void creditRejectsAMissingReference() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/billing/credit")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"amount":"20.00","currency":"CNY"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertEquals(List.of(), billing.creditedReferences);
    }

    @Test
    void creditRejectsACurrencyMismatch() throws Exception {
        billing.creditFailure = new BizException(OpsErrorCode.INVALID_AMOUNT, "CNY");

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/billing/credit")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"amount":"20.00","currency":"CNY","reference":"top-up-1"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("OPS_6003"));
    }

    @Test
    void ledgerReturnsTheStateOfTheTaskLedgerRow() throws Exception {
        Id taskId = Id.generate();
        Id ledgerId = Id.generate();
        ledgerQuery.ledger = Optional.of(new TaskLedger(taskId, ledgerId, 500L, "CNY", LedgerState.RESERVED));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/billing/tasks/{taskId}", taskId.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taskId").value(taskId.value()))
                .andExpect(jsonPath("$.ledgerId").value(ledgerId.value()))
                .andExpect(jsonPath("$.state").value("RESERVED"))
                .andExpect(jsonPath("$.amount").value("5.00"))
                .andExpect(jsonPath("$.currency").value("CNY"));
    }

    @Test
    void ledgerOfAnUnknownTaskReturns404() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/billing/tasks/{taskId}", Id.generate().value()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1008"));
    }

    @Test
    void ledgerRejectsANonUuidTaskId() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/billing/tasks/{taskId}", "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void quoteNormalizesTheEstimateToScaleTwoAndTheCanonicalCurrency() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/billing/quote")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"estimatedCost":"12.345","currency":"cny"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value("12.35"))
                .andExpect(jsonPath("$.currency").value("CNY"));
    }

    @Test
    void quoteRejectsANegativeEstimate() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/billing/quote")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"estimatedCost":"-0.01","currency":"CNY"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void quoteRejectsAMalformedAmount() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/billing/quote")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"estimatedCost":"ten dollars","currency":"CNY"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void quoteRejectsAnUnknownCurrency() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/billing/quote")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"estimatedCost":"1.00","currency":"not-a-currency"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void quoteRejectsAMissingEstimate() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/billing/quote")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"currency":"CNY"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void pricingQuoteReturnsTheImageTierPrice() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/billing/pricing/quote")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"capability":"image","resolutionTier":"2K","count":3}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value("1.20"))
                .andExpect(jsonPath("$.currency").value("USD"));
    }

    @Test
    void pricingQuoteDefaultsToASingleImage() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/billing/pricing/quote")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"capability":"image"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value("0.10"));
    }

    @Test
    void pricingQuoteReturnsTheVideoModePrice() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/billing/pricing/quote")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"capability":"video","videoMode":"pro","seconds":4}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value("3.00"))
                .andExpect(jsonPath("$.currency").value("USD"));
    }

    @Test
    void pricingQuoteReturnsTheLlmTokenPrice() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/billing/pricing/quote")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"capability":"llm","inputTokens":1000,"outputTokens":1000}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value("0.09"));
    }

    @Test
    void pricingQuoteRejectsANegativeCount() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/billing/pricing/quote")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"capability":"image","count":-1}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void pricingQuoteRejectsAMissingCapability() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/billing/pricing/quote")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"resolutionTier":"2K"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void pricingQuoteRejectsAnUnknownCapability() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/billing/pricing/quote")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"capability":"audio"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1002"));
    }

    @Test
    void pricingQuoteFallsBackToTheUntieredVideoRule() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/billing/pricing/quote")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"capability":"video","videoMode":"cinematic","seconds":2}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value("0.50"));
    }

    @Test
    void releaseReturns200AndReleasesTheReservationOnce() throws Exception {
        Id taskId = Id.generate();

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/billing/tasks/{taskId}/release", taskId.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"));

        assertEquals(List.of(taskId), billing.released);
    }

    @Test
    void releaseOfASettledReservationReturns409() throws Exception {
        billing.releaseFailure = new BizException(OpsErrorCode.RESERVATION_MISSING, "task-1");

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/billing/tasks/{taskId}/release", Id.generate().value()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OPS_6002"));
    }

    @Test
    void releaseRejectsANonUuidTaskId() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/billing/tasks/{taskId}/release", "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertEquals(List.of(), billing.released);
    }

    private static final class StubBillingGateway implements BillingGateway {

        private final List<Id> released = new ArrayList<>();
        private final List<String> creditedReferences = new ArrayList<>();
        private final List<Money> creditedAmounts = new ArrayList<>();
        private Money balance = Money.zero("CNY");
        private BizException balanceFailure;
        private BizException releaseFailure;
        private BizException creditFailure;

        @Override
        public Money balance() {
            if (balanceFailure != null) {
                throw balanceFailure;
            }
            return balance;
        }

        @Override
        public void reserve(Id taskId, Money estimatedCost, String requestHash) {
            throw new AssertionError("reserve must not be called");
        }

        @Override
        public void settle(Id taskId, Money actualCost) {
            throw new AssertionError("settle must not be called");
        }

        @Override
        public void release(Id taskId) {
            if (releaseFailure != null) {
                throw releaseFailure;
            }
            released.add(taskId);
        }

        @Override
        public void forfeit(Id taskId) {
            throw new AssertionError("forfeit must not be called");
        }

        @Override
        public void credit(String reference, Money amount) {
            if (creditFailure != null) {
                throw creditFailure;
            }
            creditedReferences.add(reference);
            creditedAmounts.add(amount);
        }
    }

    private static final class StubTaskLedgerQuery implements TaskLedgerQuery {

        private Optional<TaskLedger> ledger = Optional.empty();

        @Override
        public Optional<TaskLedger> findTaskLedger(Id taskId) {
            return ledger;
        }
    }
}
