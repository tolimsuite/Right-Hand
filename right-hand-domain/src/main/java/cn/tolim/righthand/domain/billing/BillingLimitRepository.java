package cn.tolim.righthand.domain.billing;

import cn.tolim.righthand.communal.id.Id;

import java.util.List;

public interface BillingLimitRepository {

    List<BillingLimit> findByWallet(Id walletId);

    void upsert(BillingLimit limit);
}
