package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.billing.BillingLimit;
import cn.tolim.righthand.domain.billing.BillingLimitRepository;
import cn.tolim.righthand.domain.billing.BillingPeriod;
import cn.tolim.righthand.ops.BillingLimitService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BillingLimitControllerTest {

    private static final Id WALLET_ID = Id.generate();
    private static final Instant NOW = Instant.parse("2026-12-11T12:00:00Z");

    private final RecordingBillingLimitRepository repository = new RecordingBillingLimitRepository();
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new BillingLimitController(new BillingLimitService(repository, WALLET_ID,
                    Clock.fixed(NOW, ZoneOffset.UTC))))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void listsTheStoredLimits() throws Exception {
        repository.seed(BillingPeriod.DAILY, "10.00");
        repository.seed(BillingPeriod.MONTHLY, "200.00");

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/billing/limits"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.limits.length()").value(2))
                .andExpect(jsonPath("$.limits[0].period").value("DAILY"))
                .andExpect(jsonPath("$.limits[0].amount").value("10.00"))
                .andExpect(jsonPath("$.limits[1].period").value("MONTHLY"))
                .andExpect(jsonPath("$.limits[1].amount").value("200.00"));
    }

    @Test
    void listsAnEmptyLimitsViewWhenNothingIsConfigured() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/billing/limits"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.limits.length()").value(0));
    }

    @Test
    void upsertsTheLimitOfTheGivenPeriodAndReturnsTheStoredLimits() throws Exception {
        mockMvc.perform(put("/apis/right-hand.tolim.cn/v1/billing/limits")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"period":"MONTHLY","amount":"100.5"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.limits.length()").value(1))
                .andExpect(jsonPath("$.limits[0].period").value("MONTHLY"))
                .andExpect(jsonPath("$.limits[0].amount").value("100.50"));

        assertEquals(WALLET_ID, repository.upserted.get(0).walletId());
        assertEquals(BillingPeriod.MONTHLY, repository.upserted.get(0).period());
        assertEquals(new BigDecimal("100.50"), repository.upserted.get(0).amount());
    }

    @Test
    void upsertReplacesTheAmountOfAnExistingPeriod() throws Exception {
        repository.seed(BillingPeriod.DAILY, "10.00");

        mockMvc.perform(put("/apis/right-hand.tolim.cn/v1/billing/limits")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"period":"DAILY","amount":"25.00"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.limits.length()").value(1))
                .andExpect(jsonPath("$.limits[0].amount").value("25.00"));
    }

    @Test
    void rejectsAMalformedAmount() throws Exception {
        mockMvc.perform(put("/apis/right-hand.tolim.cn/v1/billing/limits")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"period":"DAILY","amount":"ten"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertEquals(List.of(), repository.upserted);
    }

    @Test
    void rejectsANonPositiveAmount() throws Exception {
        mockMvc.perform(put("/apis/right-hand.tolim.cn/v1/billing/limits")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"period":"DAILY","amount":"-1"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        mockMvc.perform(put("/apis/right-hand.tolim.cn/v1/billing/limits")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"period":"DAILY","amount":"0"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertEquals(List.of(), repository.upserted);
    }

    @Test
    void rejectsAnUnknownPeriod() throws Exception {
        mockMvc.perform(put("/apis/right-hand.tolim.cn/v1/billing/limits")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"period":"YEARLY","amount":"10.00"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1002"));
    }

    @Test
    void rejectsAMissingPeriod() throws Exception {
        mockMvc.perform(put("/apis/right-hand.tolim.cn/v1/billing/limits")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"amount":"10.00"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    private static final class RecordingBillingLimitRepository implements BillingLimitRepository {

        private final Map<BillingPeriod, BillingLimit> limits = new LinkedHashMap<>();
        private final List<BillingLimit> upserted = new ArrayList<>();

        void seed(BillingPeriod period, String amount) {
            BillingLimit limit = new BillingLimit(Id.generate(), WALLET_ID, period, new BigDecimal(amount), NOW,
                    NOW);
            limits.put(period, limit);
        }

        @Override
        public List<BillingLimit> findByWallet(Id walletId) {
            return limits.values().stream().toList();
        }

        @Override
        public void upsert(BillingLimit limit) {
            upserted.add(limit);
            limits.put(limit.period(), limit);
        }
    }
}
