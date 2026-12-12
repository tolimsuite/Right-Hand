package cn.tolim.righthand.mgt.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.domain.billing.BillingLimit;
import cn.tolim.righthand.domain.billing.BillingPeriod;
import cn.tolim.righthand.ops.BillingAdministration;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BillingAdminControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");

    private final StubBillingAdministration billing = new StubBillingAdministration();
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new BillingAdminController(billing))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void allocateReturnsTheUpdatedBalanceAndForwardsTheAllocation() throws Exception {
        billing.balance = Money.of("120.00", "CNY");

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/billing/allocations")
                        .principal(admin("admin-sub"))
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"amount":"100.00","currency":"CNY","reason":"Q4 enterprise quota",
                                 "reference":"alloc-1"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value("120.00"))
                .andExpect(jsonPath("$.currency").value("CNY"));

        assertEquals("alloc-1", billing.allocatedReference);
        assertEquals(Money.of("100.00", "CNY"), billing.allocatedAmount);
        assertEquals("Q4 enterprise quota", billing.allocatedReason);
        assertEquals("admin-sub", billing.allocatedActor);
    }

    @Test
    void allocateUsesTheOidcSubjectAsTheActor() throws Exception {
        OidcUser oidcUser = mock(OidcUser.class);
        when(oidcUser.getSubject()).thenReturn("oidc-sub");
        Authentication authentication = new UsernamePasswordAuthenticationToken(oidcUser, "n/a", List.of());

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/billing/allocations")
                        .principal(authentication)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"amount":"10.00","currency":"CNY","reason":"top up","reference":"alloc-2"}
                                """))
                .andExpect(status().isOk());

        assertEquals("oidc-sub", billing.allocatedActor);
    }

    @Test
    void allocateRejectsAMissingReason() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/billing/allocations")
                        .principal(admin("admin-sub"))
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"amount":"100.00","currency":"CNY","reference":"alloc-1"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertNull(billing.allocatedReference);
    }

    @Test
    void allocateRejectsAMissingReference() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/billing/allocations")
                        .principal(admin("admin-sub"))
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"amount":"100.00","currency":"CNY","reason":"Q4 enterprise quota"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertNull(billing.allocatedReference);
    }

    @Test
    void upsertLimitReturnsTheStoredLimitsAndForwardsTheAdministrator() throws Exception {
        billing.limits = List.of(new BillingLimit(Id.generate(), Id.generate(), BillingPeriod.MONTHLY,
                new BigDecimal("100.50"), NOW, NOW));

        mockMvc.perform(put("/apis/right-hand.tolim.cn/v1/billing/limits")
                        .principal(admin("admin-sub"))
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"period":"MONTHLY","amount":"100.50"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.limits.length()").value(1))
                .andExpect(jsonPath("$.limits[0].period").value("MONTHLY"))
                .andExpect(jsonPath("$.limits[0].amount").value("100.50"));

        assertEquals(BillingPeriod.MONTHLY, billing.limitPeriod);
        assertEquals(new BigDecimal("100.50"), billing.limitAmount);
        assertEquals("admin-sub", billing.limitActor);
    }

    @Test
    void upsertLimitRejectsAnUnknownPeriod() throws Exception {
        mockMvc.perform(put("/apis/right-hand.tolim.cn/v1/billing/limits")
                        .principal(admin("admin-sub"))
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"period":"YEARLY","amount":"100.50"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1002"));

        assertNull(billing.limitPeriod);
    }

    @Test
    void releaseReturns204AndForwardsTheTaskAndAdministrator() throws Exception {
        Id taskId = Id.generate();

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/billing/tasks/{taskId}/release", taskId.value())
                        .principal(admin("admin-sub")))
                .andExpect(status().isNoContent());

        assertEquals(taskId, billing.releasedTaskId);
        assertEquals("admin-sub", billing.releasedActor);
    }

    @Test
    void releaseRejectsANonUuidTaskId() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/billing/tasks/{taskId}/release", "not-a-uuid")
                        .principal(admin("admin-sub")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertNull(billing.releasedTaskId);
    }

    private static Authentication admin(String name) {
        return new UsernamePasswordAuthenticationToken(name, "n/a", List.of());
    }

    private static final class StubBillingAdministration implements BillingAdministration {

        private Money balance = Money.zero("CNY");
        private List<BillingLimit> limits = List.of();
        private String allocatedReference;
        private Money allocatedAmount;
        private String allocatedReason;
        private String allocatedActor;
        private BillingPeriod limitPeriod;
        private BigDecimal limitAmount;
        private String limitActor;
        private Id releasedTaskId;
        private String releasedActor;

        @Override
        public Money balance() {
            return balance;
        }

        @Override
        public void allocate(String reference, Money amount, String reason, String actorId) {
            allocatedReference = reference;
            allocatedAmount = amount;
            allocatedReason = reason;
            allocatedActor = actorId;
        }

        @Override
        public void release(Id taskId, String actorId) {
            releasedTaskId = taskId;
            releasedActor = actorId;
        }

        @Override
        public List<BillingLimit> upsertLimit(BillingPeriod period, BigDecimal amount, String actorId) {
            limitPeriod = period;
            limitAmount = amount;
            limitActor = actorId;
            return limits;
        }
    }
}
