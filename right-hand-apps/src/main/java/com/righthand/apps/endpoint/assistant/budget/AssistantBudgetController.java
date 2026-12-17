package com.righthand.apps.endpoint.assistant.budget;

import com.righthand.assistant.service.budget.AssistantBudgetService;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import java.math.BigDecimal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/assistant")
public class AssistantBudgetController {
    private final AssistantBudgetService budgetService;
    private final IdentityService identityService;

    public AssistantBudgetController(
            AssistantBudgetService budgetService, IdentityService identityService) {
        this.budgetService = budgetService;
        this.identityService = identityService;
    }

    @GetMapping("/sessions/{sessionId}/budget")
    @PreAuthorize("hasAuthority('assistant:read')")
    public AssistantBudgetService.BudgetDetailView detail(@PathVariable long sessionId) {
        return budgetService.detail(sessionId, identityService.currentPrincipal());
    }

    @PostMapping("/sessions/{sessionId}/budget/revise")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantBudgetService.BudgetDetailView revise(
            @PathVariable long sessionId, @Valid @RequestBody BudgetReviseRequest request) {
        return budgetService.revise(
                sessionId,
                request.maxTotalCost(),
                request.maxRunCost(),
                request.expectedRevision(),
                identityService.currentPrincipal());
    }

    public record BudgetReviseRequest(
            @DecimalMin("0") BigDecimal maxTotalCost,
            @DecimalMin("0") BigDecimal maxRunCost,
            @Min(0) Long expectedRevision) {
    }
}
