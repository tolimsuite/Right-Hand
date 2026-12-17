package com.righthand.apps.endpoint.runtime;

import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.identity.service.IdentityService;
import com.righthand.runtime.service.RuntimeExecutionService;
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
public class RuntimeSandboxSessionController {
    private final RuntimeExecutionService runtimeExecutionService;
    private final SandboxService sandboxService;
    private final IdentityService identityService;

    public RuntimeSandboxSessionController(
            RuntimeExecutionService runtimeExecutionService,
            SandboxService sandboxService,
            IdentityService identityService) {
        this.runtimeExecutionService = runtimeExecutionService;
        this.sandboxService = sandboxService;
        this.identityService = identityService;
    }

    @GetMapping("/runtime/runs/{runId}/sandbox-sessions")
    @PreAuthorize("hasAuthority('runtime:read')")
    public List<SandboxSessionView> sandboxSessions(@PathVariable long runId) {
        LocalPrincipal actor = identityService.currentPrincipal();
        runtimeExecutionService.getRun(runId, actor);
        return sandboxService.findByRuntimeRunId(runId);
    }
}
