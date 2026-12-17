package com.righthand.apps.endpoint.assistant.governance;

import com.righthand.assistant.service.governance.AssistantMgtService;
import com.righthand.assistant.service.budget.AssistantBudgetService;
import com.righthand.assistant.service.input.AssistantInputService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import java.util.function.Function;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/assistant/mgt")
@PreAuthorize("hasAuthority('assistant:mgt')")
public class AssistantMgtController {
    private final AssistantMgtService mgtService;

    public AssistantMgtController(AssistantMgtService mgtService) {
        this.mgtService = mgtService;
    }

    @GetMapping("/runs")
    public PageResponse<AssistantMgtService.MgtRunView> listRuns(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long sessionId,
            @RequestParam(required = false) Long ownerUserId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                mgtService.listRuns(status, sessionId, ownerUserId, page, size),
                Function.identity());
    }

    @GetMapping("/runs/{runId}")
    public AssistantMgtService.MgtRunDetailView getRun(@PathVariable long runId) {
        return mgtService.getRun(runId);
    }

    @GetMapping("/tools")
    public PageResponse<AssistantMgtService.ToolView> toolCatalog(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(mgtService.toolCatalog(page, size), Function.identity());
    }

    @GetMapping("/budgets")
    public PageResponse<AssistantBudgetService.BudgetDetailView> listBudgets(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(mgtService.listBudgets(page, size), Function.identity());
    }

    @GetMapping("/budgets/{budgetId}")
    public AssistantBudgetService.BudgetDetailView getBudget(@PathVariable long budgetId) {
        return mgtService.getBudget(budgetId);
    }

    @GetMapping("/input-requests")
    public PageResponse<AssistantInputService.InputRequestView> listInputs(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long runId,
            @RequestParam(required = false) Long ownerUserId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                mgtService.listInputs(status, runId, ownerUserId, page, size),
                Function.identity());
    }

    @GetMapping("/input-requests/{inputId}")
    public AssistantInputService.InputRequestView getInput(@PathVariable long inputId) {
        return mgtService.getInput(inputId);
    }
}
