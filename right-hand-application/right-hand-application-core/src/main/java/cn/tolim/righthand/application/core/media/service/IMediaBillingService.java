package cn.tolim.righthand.application.core.media.service;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;

public interface IMediaBillingService {

    void prepareBilling(RightHandMediaTask task, AiModelConfigVo modelConfig);

    boolean settleBilling(RightHandMediaTask task);

    boolean refundBilling(RightHandMediaTask task);

    int retryStaleBillings(int batchSize);
}
