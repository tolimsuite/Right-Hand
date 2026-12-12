package cn.tolim.righthand.ops;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.domain.billing.BillingLimit;
import cn.tolim.righthand.domain.billing.BillingPeriod;

import java.math.BigDecimal;
import java.util.List;

public interface BillingAdministration {

    Money balance();

    void allocate(String reference, Money amount, String reason, String actorId);

    void release(Id taskId, String actorId);

    List<BillingLimit> upsertLimit(BillingPeriod period, BigDecimal amount, String actorId);
}
