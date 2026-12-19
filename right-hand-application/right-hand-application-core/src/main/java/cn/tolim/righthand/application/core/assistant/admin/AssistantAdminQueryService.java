package cn.tolim.righthand.application.core.assistant.admin;

import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminRequests.BudgetQuery;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminRequests.InputQuery;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminRequests.RunQuery;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminRequests.ToolQuery;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminViews.BudgetAuthorizationDetail;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminViews.BudgetAuthorizationSummary;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminViews.InputRequestDetail;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminViews.InputRequestSummary;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminViews.PageView;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminViews.RunDetail;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminViews.RunSummary;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminViews.ToolCatalogItem;

public interface AssistantAdminQueryService {
    PageView<RunSummary> listRuns(RunQuery request);

    RunDetail getRunDetail(Long runId);

    PageView<ToolCatalogItem> listTools(ToolQuery request);

    PageView<BudgetAuthorizationSummary> listBudgets(BudgetQuery request);

    BudgetAuthorizationDetail getBudgetDetail(Long authorizationId);

    PageView<InputRequestSummary> listInputs(InputQuery request);

    InputRequestDetail getInputDetail(Long requestId);
}
