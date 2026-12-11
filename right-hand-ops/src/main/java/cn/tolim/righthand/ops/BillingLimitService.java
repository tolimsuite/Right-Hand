package cn.tolim.righthand.ops;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.billing.BillingLimit;
import cn.tolim.righthand.domain.billing.BillingLimitRepository;
import cn.tolim.righthand.domain.billing.BillingPeriod;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;

public final class BillingLimitService {

    private final BillingLimitRepository limitRepository;
    private final Id walletId;
    private final Clock clock;

    public BillingLimitService(BillingLimitRepository limitRepository, Id walletId, Clock clock) {
        this.limitRepository = Validate.notNull(limitRepository, "limitRepository");
        this.walletId = Validate.notNull(walletId, "walletId");
        this.clock = Validate.notNull(clock, "clock");
    }

    public List<BillingLimit> list() {
        return limitRepository.findByWallet(walletId);
    }

    public List<BillingLimit> upsert(BillingPeriod period, BigDecimal amount) {
        BillingLimit desired = new BillingLimit(Id.generate(), walletId, period, amount, clock.instant(),
                clock.instant());
        limitRepository.upsert(desired);
        return limitRepository.findByWallet(walletId);
    }
}
