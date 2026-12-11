package cn.tolim.righthand.ops;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.billing.BillingLimit;
import cn.tolim.righthand.domain.billing.BillingLimitRepository;
import cn.tolim.righthand.domain.billing.BillingPeriod;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BillingLimitServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-11T12:00:00Z");
    private static final Id WALLET_ID = Id.generate();
    private static final Id LIMIT_ID = Id.generate();

    private final InMemoryBillingLimitRepository repository = new InMemoryBillingLimitRepository();
    private final BillingLimitService service = new BillingLimitService(repository, WALLET_ID,
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void listReturnsTheLimitsOfTheConfiguredWallet() {
        BillingLimit daily = new BillingLimit(LIMIT_ID, WALLET_ID, BillingPeriod.DAILY,
                new BigDecimal("10.00"), NOW, NOW);
        repository.seed(daily);
        repository.seed(new BillingLimit(Id.generate(), Id.generate(), BillingPeriod.MONTHLY,
                new BigDecimal("99.00"), NOW, NOW));

        assertEquals(List.of(daily), service.list());
    }

    @Test
    void upsertStoresTheNormalizedAmountAndReturnsTheStoredLimits() {
        List<BillingLimit> limits = service.upsert(BillingPeriod.MONTHLY, new BigDecimal("100.005"));

        assertEquals(1, limits.size());
        BillingLimit stored = limits.get(0);
        assertEquals(WALLET_ID, stored.walletId());
        assertEquals(BillingPeriod.MONTHLY, stored.period());
        assertEquals("100.01", stored.amount().toPlainString());
        assertEquals(NOW, stored.updatedAt());
    }

    @Test
    void upsertReplacesTheAmountOfTheExistingPeriodAndKeepsItsIdentity() {
        BillingLimit daily = new BillingLimit(LIMIT_ID, WALLET_ID, BillingPeriod.DAILY,
                new BigDecimal("10.00"), NOW.minusSeconds(60), NOW.minusSeconds(60));
        repository.seed(daily);

        BillingLimit stored = service.upsert(BillingPeriod.DAILY, new BigDecimal("25.00")).get(0);

        assertEquals(LIMIT_ID, stored.limitId());
        assertEquals(NOW.minusSeconds(60), stored.createdAt());
        assertEquals(NOW, stored.updatedAt());
        assertEquals("25.00", stored.amount().toPlainString());
    }

    @Test
    void upsertKeepsEachPeriodIndependent() {
        service.upsert(BillingPeriod.DAILY, new BigDecimal("10.00"));
        service.upsert(BillingPeriod.WEEKLY, new BigDecimal("50.00"));

        assertEquals(List.of(BillingPeriod.DAILY, BillingPeriod.WEEKLY),
                service.list().stream().map(BillingLimit::period).sorted().toList());
    }

    @Test
    void storedAmountNeverLosesTrailingZerosOfTheMoneyScale() {
        BillingLimit stored = service.upsert(BillingPeriod.DAILY, new BigDecimal("10.5")).get(0);

        assertEquals("10.50", stored.amount().toPlainString());
        assertEquals(1050L, stored.amountMinor());
    }

    private static final class InMemoryBillingLimitRepository implements BillingLimitRepository {

        private final Map<BillingPeriod, BillingLimit> limits = new LinkedHashMap<>();

        void seed(BillingLimit limit) {
            limits.put(limit.period(), limit);
        }

        @Override
        public List<BillingLimit> findByWallet(Id walletId) {
            return limits.values().stream().filter(limit -> limit.walletId().equals(walletId)).toList();
        }

        @Override
        public void upsert(BillingLimit limit) {
            BillingLimit existing = limits.get(limit.period());
            BillingLimit stored = existing == null
                    ? limit
                    : new BillingLimit(existing.limitId(), limit.walletId(), limit.period(), limit.amount(),
                            existing.createdAt(), limit.updatedAt());
            limits.put(limit.period(), stored);
        }
    }
}
