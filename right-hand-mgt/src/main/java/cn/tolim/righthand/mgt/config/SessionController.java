package cn.tolim.righthand.mgt.config;

import cn.tolim.righthand.request.web.ApiRoutes;
import jakarta.servlet.http.HttpServletRequest;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.DeferredCsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SessionController {

    @Operation(summary = "获取 CSRF 令牌")
    @GetMapping(ApiRoutes.SESSION + "/csrf")
    public CsrfTokenView csrf(HttpServletRequest request) {
        CsrfToken token = deferredToken(request).get();
        return new CsrfTokenView(token.getToken(), token.getHeaderName());
    }

    public record CsrfTokenView(String token, String headerName) {
    }

    private static DeferredCsrfToken deferredToken(HttpServletRequest request) {
        if (request.getAttribute(DeferredCsrfToken.class.getName()) instanceof DeferredCsrfToken deferred) {
            return deferred;
        }
        throw new IllegalStateException("csrf filter did not expose a deferred token");
    }
}
