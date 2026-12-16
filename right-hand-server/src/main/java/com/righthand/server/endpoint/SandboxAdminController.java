package com.righthand.server.endpoint;

import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.identity.service.IdentityService;
import com.righthand.sandbox.service.SandboxService;
import com.righthand.sandbox.service.SandboxSessionView;
import com.righthand.server.api.ApiPaths;
import com.righthand.server.api.PageResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/admin/sandbox")
public class SandboxAdminController {
    private final SandboxService sandboxService;
    private final IdentityService identityService;

    public SandboxAdminController(SandboxService sandboxService, IdentityService identityService) {
        this.sandboxService = sandboxService;
        this.identityService = identityService;
    }

    @GetMapping("/sessions")
    @PreAuthorize("hasAuthority('sandbox:manage')")
    public PageResponse<SandboxSessionView> listSessions(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        LocalPrincipal actor = identityService.currentPrincipal();
        return PageResponse.from(
                sandboxService.listSessions(actor.id(), true, status, page, size),
                view -> view);
    }
}
