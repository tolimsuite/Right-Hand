package cn.tolim.righthand.domain.billing;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.money.Money;

public interface BillingGateway {

    Money balance();

    void reserve(Id taskId, Money estimatedCost, String requestHash);

    void settle(Id taskId, Money actualCost);

    void release(Id taskId);

    void forfeit(Id taskId);

    void credit(String reference, Money amount);
}
