package com.righthand.apps.endpoint.assistant.sandbox;

import com.righthand.assistant.service.run.AssistantAgentService;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.identity.service.IdentityService;
import com.righthand.sandbox.service.SandboxService;
import com.righthand.sandbox.service.SandboxSessionView;
import com.righthand.support.ApiPaths;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH)
public class AssistantSandboxSessionController {
    private final AssistantAgentService assistantAgentService;
    private final SandboxService sandboxService;
    private final IdentityService identityService;

    public AssistantSandboxSessionController(
            AssistantAgentService assistantAgentService,
            SandboxService sandboxService,
            IdentityService identityService) {
        this.assistantAgentService = assistantAgentService;
        this.sandboxService = sandboxService;
        this.identityService = identityService;
    }

    @GetMapping("/assistant/runs/{runId}/sandbox-sessions")
    @PreAuthorize("hasAuthority('assistant:read')")
    public List<SandboxSessionView> sandboxSessions(@PathVariable long runId) {
        LocalPrincipal actor = identityService.currentPrincipal();
        assistantAgentService.requireRunReadable(runId, actor);
        return sandboxService.findByAssistantRunId(runId);
    }
}
