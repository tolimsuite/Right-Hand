package cn.tolim.righthand.application.core.rps.service;

import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;

public interface ITaskResumeService {
    Object resume(Long taskId, Long userId);

    BillingQuoteVO quoteResume(Long taskId, Long userId);
}
