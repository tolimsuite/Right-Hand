package com.righthand.server.endpoint;

import com.righthand.assistant.service.AssistantAdminService;
import com.righthand.assistant.service.AssistantBudgetService;
import com.righthand.assistant.service.AssistantInputService;
import com.righthand.server.api.ApiPaths;
import com.righthand.server.api.PageResponse;
import java.util.function.Function;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/assistant/admin")
@PreAuthorize("hasAuthority('assistant:admin')")
public class AssistantAdminController {
    private final AssistantAdminService adminService;

    public AssistantAdminController(AssistantAdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/runs")
    public PageResponse<AssistantAdminService.AdminRunView> listRuns(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long sessionId,
            @RequestParam(required = false) Long ownerUserId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                adminService.listRuns(status, sessionId, ownerUserId, page, size),
                Function.identity());
    }

    @GetMapping("/runs/{runId}")
    public AssistantAdminService.AdminRunDetailView getRun(@PathVariable long runId) {
        return adminService.getRun(runId);
    }

    @GetMapping("/tools")
    public PageResponse<AssistantAdminService.ToolView> toolCatalog(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(adminService.toolCatalog(page, size), Function.identity());
    }

    @GetMapping("/budgets")
    public PageResponse<AssistantBudgetService.BudgetDetailView> listBudgets(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(adminService.listBudgets(page, size), Function.identity());
    }

    @GetMapping("/budgets/{budgetId}")
    public AssistantBudgetService.BudgetDetailView getBudget(@PathVariable long budgetId) {
        return adminService.getBudget(budgetId);
    }

    @GetMapping("/input-requests")
    public PageResponse<AssistantInputService.InputRequestView> listInputs(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long runId,
            @RequestParam(required = false) Long ownerUserId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                adminService.listInputs(status, runId, ownerUserId, page, size),
                Function.identity());
    }

    @GetMapping("/input-requests/{inputId}")
    public AssistantInputService.InputRequestView getInput(@PathVariable long inputId) {
        return adminService.getInput(inputId);
    }
}
