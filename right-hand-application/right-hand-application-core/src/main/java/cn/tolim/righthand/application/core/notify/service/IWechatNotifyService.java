package cn.tolim.righthand.application.core.notify.service;

import cn.tolim.righthand.application.core.notify.vo.WechatNotifyPreferenceVO;
import cn.tolim.righthand.application.core.notify.vo.WechatTemplateSendResult;
import java.math.BigDecimal;

public interface IWechatNotifyService {
    String AUDIT_EVENT_SUBMITTED = "submitted";

    String AUDIT_EVENT_PASSED = "passed";

    String AUDIT_EVENT_REJECTED = "rejected";

    String AUDIT_EVENT_PUBLISHED = "published";

    String AUDIT_EVENT_REVOKED = "revoked";

    void notifyTaskStarted(Long taskId);

    void notifyTaskTerminal(Long taskId);

    void notifyBalanceInsufficient(Long userId, String bizType, Long bizId, BigDecimal requiredAmount);

    void notifyContentAudit(String targetType, Long targetId, String auditEvent, String reason);

    WechatNotifyPreferenceVO getPreference(Long userId);

    WechatNotifyPreferenceVO enable(Long userId);

    WechatNotifyPreferenceVO disable(Long userId);

    WechatTemplateSendResult testSend(String openid, String eventType);
}
