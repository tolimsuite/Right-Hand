package com.righthand.server.endpoint;

import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.identity.service.IdentityService;
import com.righthand.server.api.ApiPaths;
import java.util.Set;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/identity")
public class IdentityController {
    private final IdentityService identityService;

    public IdentityController(IdentityService identityService) {
        this.identityService = identityService;
    }

    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    public IdentityMeResponse me() {
        LocalPrincipal principal = identityService.currentPrincipal();
        return new IdentityMeResponse(
                principal.id(),
                principal.issuer(),
                principal.subject(),
                principal.username(),
                principal.email(),
                principal.roles(),
                principal.permissions());
    }

    public record IdentityMeResponse(
            long id,
            String issuer,
            String subject,
            String username,
            String email,
            Set<String> roles,
            Set<String> permissions) {
    }
}
