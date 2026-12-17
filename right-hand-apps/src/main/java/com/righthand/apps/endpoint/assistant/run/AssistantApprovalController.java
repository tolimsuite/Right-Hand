package com.righthand.apps.endpoint.assistant.run;

import com.righthand.apps.api.PageResponse;
import com.righthand.apps.endpoint.assistant.session.AssistantController;
import com.righthand.assistant.service.run.AssistantAgentService;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/assistant/approvals")
public class AssistantApprovalController {
    private final AssistantAgentService assistantAgentService;
    private final IdentityService identityService;

    public AssistantApprovalController(
            AssistantAgentService assistantAgentService, IdentityService identityService) {
        this.assistantAgentService = assistantAgentService;
        this.identityService = identityService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('assistant:read')")
    public PageResponse<AssistantController.AgentToolCallResponse> listApprovals(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                assistantAgentService.listPendingApprovals(page, size, identityService.currentPrincipal()),
                AssistantController::toAgentToolCallResponse);
    }

    @PostMapping("/{toolCallId}/approve")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantController.AgentRunResponse approve(@PathVariable long toolCallId) {
        return AssistantController.toAgentRunResponse(
                assistantAgentService.approve(toolCallId, identityService.currentPrincipal()));
    }

    @PostMapping("/{toolCallId}/reject")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantController.AgentRunResponse reject(@PathVariable long toolCallId) {
        return AssistantController.toAgentRunResponse(
                assistantAgentService.reject(toolCallId, identityService.currentPrincipal()));
    }
}
