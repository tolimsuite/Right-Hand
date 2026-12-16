package com.righthand.server.endpoint;

import com.righthand.identity.service.BrowserAuthorizationRequestResult;
import com.righthand.identity.service.BrowserLoginResult;
import com.righthand.identity.service.BrowserLoginService;
import com.righthand.server.api.ApiPaths;
import com.righthand.support.error.ValidationException;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Instant;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/auth/browser")
@ConditionalOnProperty(prefix = "right-hand.identity.browser", name = "enabled", havingValue = "true")
public class BrowserAuthController {
    private final BrowserLoginService browserLoginService;

    public BrowserAuthController(BrowserLoginService browserLoginService) {
        this.browserLoginService = browserLoginService;
    }

    @PostMapping("/authorization-requests")
    public ResponseEntity<BrowserAuthorizationResponse> createAuthorizationRequest(HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, CacheControl.noStore().getHeaderValue());
        BrowserAuthorizationRequestResult result = browserLoginService.createAuthorizationRequest();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new BrowserAuthorizationResponse(result.authorizationUrl(), result.expiresAt()));
    }

    @GetMapping("/callback")
    public ResponseEntity<BrowserLoginResponse> callback(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String state,
            HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, CacheControl.noStore().getHeaderValue());
        BrowserCallbackRequest request = new BrowserCallbackRequest(code, state);
        BrowserLoginResult result = browserLoginService.completeLogin(request.code(), request.state());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new BrowserLoginResponse(result.accessToken(), result.tokenType(), result.expiresAt()));
    }

    private record BrowserCallbackRequest(String code, String state) {
        private BrowserCallbackRequest {
            if (!StringUtils.hasText(code) || !StringUtils.hasText(state)) {
                throw new ValidationException("BROWSER_LOGIN_INVALID_REQUEST", "code and state are required.");
            }
        }
    }

    public record BrowserAuthorizationResponse(String authorizationUrl, Instant expiresAt) {
    }

    public record BrowserLoginResponse(String accessToken, String tokenType, Instant expiresAt) {
    }
}
