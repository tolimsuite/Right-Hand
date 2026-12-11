package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.domain.billing.BillingGateway;
import cn.tolim.righthand.ops.OpsErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BillingControllerTest {

    private final StubBillingGateway billing = new StubBillingGateway();
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new BillingController(billing))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void balanceReturnsTheWalletAmountAndCurrency() throws Exception {
        billing.balance = Money.of("12.34", "USD");

        mockMvc.perform(get("/v1/billing/balance"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value("12.34"))
                .andExpect(jsonPath("$.currency").value("USD"));
    }

    @Test
    void balanceOfAnUnknownWalletReturns404() throws Exception {
        billing.balanceFailure = new BizException(OpsErrorCode.WALLET_NOT_FOUND, "wallet-1");

        mockMvc.perform(get("/v1/billing/balance"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("OPS_6000"));
    }

    @Test
    void quoteNormalizesTheEstimateToScaleTwoAndTheCanonicalCurrency() throws Exception {
        mockMvc.perform(post("/v1/billing/quote")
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
        mockMvc.perform(post("/v1/billing/quote")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"estimatedCost":"-0.01","currency":"CNY"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void quoteRejectsAMalformedAmount() throws Exception {
        mockMvc.perform(post("/v1/billing/quote")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"estimatedCost":"ten dollars","currency":"CNY"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void quoteRejectsAnUnknownCurrency() throws Exception {
        mockMvc.perform(post("/v1/billing/quote")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"estimatedCost":"1.00","currency":"not-a-currency"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void quoteRejectsAMissingEstimate() throws Exception {
        mockMvc.perform(post("/v1/billing/quote")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"currency":"CNY"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void releaseReturns200AndReleasesTheReservationOnce() throws Exception {
        Id taskId = Id.generate();

        mockMvc.perform(post("/v1/billing/tasks/{taskId}/release", taskId.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"));

        assertEquals(List.of(taskId), billing.released);
    }

    @Test
    void releaseOfASettledReservationReturns409() throws Exception {
        billing.releaseFailure = new BizException(OpsErrorCode.RESERVATION_MISSING, "task-1");

        mockMvc.perform(post("/v1/billing/tasks/{taskId}/release", Id.generate().value()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OPS_6002"));
    }

    @Test
    void releaseRejectsANonUuidTaskId() throws Exception {
        mockMvc.perform(post("/v1/billing/tasks/{taskId}/release", "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertEquals(List.of(), billing.released);
    }

    private static final class StubBillingGateway implements BillingGateway {

        private final List<Id> released = new ArrayList<>();
        private Money balance = Money.zero("CNY");
        private BizException balanceFailure;
        private BizException releaseFailure;

        @Override
        public Money balance() {
            if (balanceFailure != null) {
                throw balanceFailure;
            }
            return balance;
        }

        @Override
        public void reserve(Id taskId, Money estimatedCost) {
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
    }
}
