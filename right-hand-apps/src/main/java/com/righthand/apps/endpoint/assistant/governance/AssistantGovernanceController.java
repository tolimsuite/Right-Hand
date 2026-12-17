package com.righthand.apps.endpoint.assistant.governance;

import com.righthand.assistant.service.governance.AssistantGovernanceService;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/assistant")
public class AssistantGovernanceController {
    private final AssistantGovernanceService governanceService;
    private final IdentityService identityService;

    public AssistantGovernanceController(
            AssistantGovernanceService governanceService, IdentityService identityService) {
        this.governanceService = governanceService;
        this.identityService = identityService;
    }

    @PostMapping("/sessions/{sessionId}/planning-quotes")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantGovernanceService.ApprovalView quotePlanning(
            @PathVariable long sessionId, @Valid @RequestBody PlanningQuoteRequest request) {
        return governanceService.quotePlanning(
                sessionId,
                request.modelCode(),
                request.content(),
                request.clientRequestId(),
                request.expiresInSeconds(),
                identityService.currentPrincipal());
    }

    @GetMapping("/planning-quotes/{quoteId}")
    @PreAuthorize("hasAuthority('assistant:read')")
    public AssistantGovernanceService.ApprovalView getPlanningQuote(@PathVariable long quoteId) {
        return governanceService.getPlanningQuote(quoteId, identityService.currentPrincipal());
    }

    @PostMapping("/planning-quotes/{quoteId}/confirm")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantGovernanceService.ApprovalView confirmPlanningQuote(@PathVariable long quoteId) {
        return governanceService.confirmPlanningQuote(quoteId, identityService.currentPrincipal());
    }

    @PostMapping("/sessions/{sessionId}/operation-quotes")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantGovernanceService.ApprovalView quoteOperation(
            @PathVariable long sessionId, @Valid @RequestBody OperationQuoteRequest request) {
        return governanceService.quoteOperation(
                sessionId,
                request.toolName(),
                request.arguments(),
                request.runId(),
                request.clientRequestId(),
                request.expiresInSeconds(),
                identityService.currentPrincipal());
    }

    @GetMapping("/operation-quotes/{quoteId}")
    @PreAuthorize("hasAuthority('assistant:read')")
    public AssistantGovernanceService.ApprovalView getOperationQuote(@PathVariable long quoteId) {
        return governanceService.getApproval(quoteId, identityService.currentPrincipal());
    }

    @GetMapping("/approvals/{approvalId}")
    @PreAuthorize("hasAuthority('assistant:read')")
    public AssistantGovernanceService.ApprovalView approvalDetail(@PathVariable long approvalId) {
        return governanceService.getApproval(approvalId, identityService.currentPrincipal());
    }

    @PostMapping("/operation-quotes/{quoteId}/approve")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantGovernanceService.ApprovalView approveOperation(@PathVariable long quoteId) {
        return governanceService.approveOperation(quoteId, identityService.currentPrincipal());
    }

    @PostMapping("/operation-quotes/{quoteId}/reject")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantGovernanceService.ApprovalView rejectOperation(@PathVariable long quoteId) {
        return governanceService.rejectOperation(quoteId, identityService.currentPrincipal());
    }

    @PostMapping("/operation-quotes/{quoteId}/effect")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantGovernanceService.ApprovalView resolveEffect(
            @PathVariable long quoteId, @Valid @RequestBody EffectRequest request) {
        return governanceService.resolveEffect(
                quoteId, request.outcome(), request.detail(), identityService.currentPrincipal());
    }

    public record PlanningQuoteRequest(
            @NotBlank @Size(max = 128) String modelCode,
            @NotBlank @Size(max = 100000) String content,
            @NotBlank @Size(max = 128) String clientRequestId,
            @Min(60) @Max(86400) Integer expiresInSeconds) {
    }

    public record OperationQuoteRequest(
            @NotBlank @Size(max = 64) String toolName,
            JsonNode arguments,
            @Positive Long runId,
            @NotBlank @Size(max = 128) String clientRequestId,
            @Min(60) @Max(86400) Integer expiresInSeconds) {
    }

    public record EffectRequest(@NotBlank @Size(max = 24) String outcome, JsonNode detail) {
    }
}
