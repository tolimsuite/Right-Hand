package cn.tolim.righthand.application.core.assistant.creative.service;

import cn.tolim.righthand.application.core.assistant.creative.dto.CreativeRequests;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetContext;
import cn.tolim.righthand.application.core.runtime.tool.RuntimeToolInvocation;
import cn.tolim.righthand.application.core.runtime.tool.RuntimeToolPreparedInvocation;
import cn.tolim.righthand.application.core.runtime.tool.RuntimeToolResult;

public interface CreativeTextGenerationService {
    String BUSINESS_FUNC_CODE = "ASSISTANT_CREATIVE_TEXT";

    CreativeRequests.PreparedTextSubmit prepareRequest(
            RuntimeToolInvocation invocation, CreativeRequests.TextSubmit request);

    RuntimeToolResult submitPrepared(
            RuntimeToolPreparedInvocation invocation,
            CreativeRequests.PreparedTextSubmit prepared,
            BillingBudgetContext billingBudgetContext);
}
