package cn.tolim.righthand.portal.config;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.audit.AuditEvent;
import cn.tolim.righthand.domain.audit.AuditRepository;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

import java.io.IOException;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;

final class LoginAudits implements AuthenticationSuccessHandler, AuthenticationFailureHandler {

    static final String SUCCESS_EVENT_CODE = "PORTAL_LOGIN_SUCCEEDED";
    static final String FAILURE_EVENT_CODE = "PORTAL_LOGIN_FAILED";

    private final AuthenticationSuccessHandler successHandler;
    private final AuthenticationFailureHandler failureHandler;
    private final AuditRepository auditRepository;
    private final Clock clock;

    LoginAudits(AuthenticationSuccessHandler successHandler, AuthenticationFailureHandler failureHandler,
                AuditRepository auditRepository, Clock clock) {
        this.successHandler = Validate.notNull(successHandler, "successHandler");
        this.failureHandler = Validate.notNull(failureHandler, "failureHandler");
        this.auditRepository = Validate.notNull(auditRepository, "auditRepository");
        this.clock = Validate.notNull(clock, "clock");
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException, ServletException {
        append(SUCCESS_EVENT_CODE, authentication.getName(), "SUCCESS", null);
        successHandler.onAuthenticationSuccess(request, response, authentication);
    }

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException exception) throws IOException, ServletException {
        append(FAILURE_EVENT_CODE, null, "FAILURE", reason(exception));
        failureHandler.onAuthenticationFailure(request, response, exception);
    }

    private void append(String code, String actorId, String outcome, String reason) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("outcome", outcome);
        if (reason != null) {
            details.put("reason", reason);
        }
        auditRepository.append(new AuditEvent(Id.generate(), code, actorId, clock.instant(), details));
    }

    private static String reason(AuthenticationException exception) {
        if (exception instanceof OAuth2AuthenticationException oauth2Exception) {
            return oauth2Exception.getError().getErrorCode();
        }
        return exception.getClass().getSimpleName();
    }
}
