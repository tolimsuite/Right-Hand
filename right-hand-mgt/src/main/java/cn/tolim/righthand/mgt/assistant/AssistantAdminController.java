package cn.tolim.righthand.mgt.assistant;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminQueryService;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminRequests.BudgetDetailRequest;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminRequests.BudgetQuery;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminRequests.InputDetailRequest;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminRequests.InputQuery;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminRequests.RunDetailRequest;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminRequests.RunQuery;
import cn.tolim.righthand.application.core.assistant.admin.AssistantAdminRequests.ToolQuery;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/assistant/admin")
public class AssistantAdminController {
    private final AssistantAdminQueryService queryService;

    public AssistantAdminController(AssistantAdminQueryService queryService) {
        this.queryService = queryService;
    }

    @PreAuthorize("@ss.hasPermi('right-hand:assistant:run:list')")
    @PostMapping("/run/list")
    public AjaxResult runList(@RequestBody RunQuery request) {
        return AjaxResult.success(queryService.listRuns(request));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:assistant:run:query')")
    @PostMapping("/run/detail")
    public AjaxResult runDetail(@Valid @RequestBody RunDetailRequest request) {
        return AjaxResult.success(queryService.getRunDetail(request.getRunId()));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:assistant:tool:query')")
    @PostMapping("/tool/catalog")
    public AjaxResult toolCatalog(@RequestBody ToolQuery request) {
        return AjaxResult.success(queryService.listTools(request));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:assistant:budget:list')")
    @PostMapping("/budget/list")
    public AjaxResult budgetList(@RequestBody BudgetQuery request) {
        return AjaxResult.success(queryService.listBudgets(request));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:assistant:budget:query')")
    @PostMapping("/budget/detail")
    public AjaxResult budgetDetail(@Valid @RequestBody BudgetDetailRequest request) {
        return AjaxResult.success(queryService.getBudgetDetail(request.getAuthorizationId()));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:assistant:input:list')")
    @PostMapping("/input/list")
    public AjaxResult inputList(@RequestBody InputQuery request) {
        return AjaxResult.success(queryService.listInputs(request));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:assistant:input:query')")
    @PostMapping("/input/detail")
    public AjaxResult inputDetail(@Valid @RequestBody InputDetailRequest request) {
        return AjaxResult.success(queryService.getInputDetail(request.getRequestId()));
    }
}
