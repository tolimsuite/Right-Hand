package com.righthand.apps.endpoint.identity;

import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import java.util.Set;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/identity")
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
                principal.userType(),
                principal.roles(),
                principal.permissions());
    }

    public record IdentityMeResponse(
            long id,
            String issuer,
            String subject,
            String username,
            String email,
            String userType,
            Set<String> roles,
            Set<String> permissions) {
    }
}
