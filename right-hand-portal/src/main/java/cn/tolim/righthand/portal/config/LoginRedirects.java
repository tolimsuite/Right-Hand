package cn.tolim.righthand.portal.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.savedrequest.SavedRequest;

import java.io.IOException;
import java.net.URI;

final class LoginRedirects implements AuthenticationSuccessHandler {

    private final HttpSessionRequestCache requestCache = new HttpSessionRequestCache();
    private final String configuredPath;

    LoginRedirects(String configuredPath) {
        this.configuredPath = validated(configuredPath);
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        String savedPath = savedPath(request, response);
        if (savedPath != null) {
            response.sendRedirect(savedPath);
            return;
        }
        if (!configuredPath.isEmpty()) {
            response.sendRedirect(configuredPath);
            return;
        }
        response.setStatus(HttpServletResponse.SC_NO_CONTENT);
    }

    private String savedPath(HttpServletRequest request, HttpServletResponse response) {
        SavedRequest saved = requestCache.getRequest(request, response);
        if (saved == null) {
            return null;
        }
        requestCache.removeRequest(request, response);
        return localPath(saved.getRedirectUrl());
    }

    private static String localPath(String redirectUrl) {
        URI uri = URI.create(redirectUrl);
        String path = uri.getRawPath();
        if (path == null || !path.startsWith("/") || path.startsWith("//")) {
            return null;
        }
        return uri.getRawQuery() == null ? path : path + "?" + uri.getRawQuery();
    }

    private static String validated(String configuredPath) {
        if (configuredPath == null || configuredPath.isBlank()) {
            return "";
        }
        String target = configuredPath.strip();
        if (!target.startsWith("/") || target.startsWith("//") || target.contains("\r") || target.contains("\n")) {
            throw new IllegalArgumentException(
                    "right-hand.security.login-success-path must be a local path: " + target);
        }
        return target;
    }
}
