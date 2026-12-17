package com.righthand.identity.security;

import com.righthand.identity.configuration.BrowserLoginProperties;
import com.righthand.identity.configuration.IdentityProperties;
import java.net.URI;
import java.util.List;
import java.util.Objects;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.ClientRegistrations;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.util.StringUtils;

public final class OidcClientRegistrationRepository implements ClientRegistrationRepository {
    public static final String REGISTRATION_ID = "brainid";
    private static final int MAX_REDIRECT_URI_LENGTH = 512;

    private final IdentityProperties identityProperties;
    private final BrowserLoginProperties browserProperties;
    private volatile ClientRegistration registration;

    public OidcClientRegistrationRepository(
            IdentityProperties identityProperties, BrowserLoginProperties browserProperties) {
        this.identityProperties = identityProperties;
        this.browserProperties = browserProperties;
        validateConfiguration(identityProperties, browserProperties);
    }

    @Override
    public ClientRegistration findByRegistrationId(String registrationId) {
        if (!REGISTRATION_ID.equals(registrationId)) {
            return null;
        }
        ClientRegistration resolved = registration;
        if (resolved == null) {
            synchronized (this) {
                resolved = registration;
                if (resolved == null) {
                    resolved = resolveRegistration();
                    registration = resolved;
                }
            }
        }
        return resolved;
    }

    private ClientRegistration resolveRegistration() {
        ClientRegistration.Builder builder = ClientRegistrations
                .fromOidcIssuerLocation(identityProperties.getIssuerUri())
                .registrationId(REGISTRATION_ID)
                .clientId(browserProperties.getClientId())
                .redirectUri(browserProperties.getRedirectUri())
                .clientName("BrainID")
                .scope(browserProperties.getScopes().toArray(String[]::new));
        if (StringUtils.hasText(browserProperties.getClientSecret())) {
            builder.clientSecret(browserProperties.getClientSecret())
                    .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_POST);
        } else {
            builder.clientAuthenticationMethod(ClientAuthenticationMethod.NONE);
        }
        return builder.build();
    }

    private static void validateConfiguration(
            IdentityProperties identityProperties, BrowserLoginProperties browserProperties) {
        if (!StringUtils.hasText(browserProperties.getClientId())) {
            throw new IllegalStateException("right-hand.identity.browser.client-id must be configured");
        }
        if (!StringUtils.hasText(browserProperties.getRedirectUri())) {
            throw new IllegalStateException("right-hand.identity.browser.redirect-uri must be configured");
        }
        if (browserProperties.getRedirectUri().length() > MAX_REDIRECT_URI_LENGTH) {
            throw new IllegalStateException("right-hand.identity.browser.redirect-uri must not exceed "
                    + MAX_REDIRECT_URI_LENGTH + " characters");
        }
        URI redirectUri = parseUri(
                browserProperties.getRedirectUri(), "right-hand.identity.browser.redirect-uri");
        if (redirectUri.getHost() == null || redirectUri.getRawUserInfo() != null
                || redirectUri.getRawFragment() != null
                || !("https".equalsIgnoreCase(redirectUri.getScheme())
                        || "http".equalsIgnoreCase(redirectUri.getScheme()))) {
            throw new IllegalStateException(
                    "right-hand.identity.browser.redirect-uri must be an absolute http or https URI "
                            + "without user info or fragment: " + browserProperties.getRedirectUri());
        }
        URI issuerUri = parseUri(identityProperties.getIssuerUri(), "right-hand.identity.issuer-uri");
        if (issuerUri.getHost() == null
                || issuerUri.getRawUserInfo() != null
                || issuerUri.getRawFragment() != null
                || !isAllowedEndpointScheme(issuerUri)) {
            throw new IllegalStateException(
                    "right-hand.identity.issuer-uri must use https unless it targets a loopback host: "
                            + identityProperties.getIssuerUri());
        }
        List<String> scopes = browserProperties.getScopes();
        if (scopes == null || scopes.isEmpty()) {
            throw new IllegalStateException("right-hand.identity.browser.scopes must not be empty");
        }
        if (!scopes.contains(OidcScopes.OPENID)) {
            throw new IllegalStateException("right-hand.identity.browser.scopes must include openid");
        }
        for (String scope : scopes) {
            if (!StringUtils.hasText(scope) || scope.chars().anyMatch(Character::isWhitespace)) {
                throw new IllegalStateException(
                        "right-hand.identity.browser.scopes contains an invalid scope: " + scope);
            }
        }
    }

    private static URI parseUri(String value, String property) {
        if (!StringUtils.hasText(value)) {
            throw new IllegalStateException(property + " must be configured");
        }
        try {
            return URI.create(value);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(property + " must be a valid URI: " + value, exception);
        }
    }

    private static boolean isAllowedEndpointScheme(URI uri) {
        return "https".equalsIgnoreCase(uri.getScheme())
                || ("http".equalsIgnoreCase(uri.getScheme()) && isLoopbackHost(uri.getHost()));
    }

    private static boolean isLoopbackHost(String host) {
        return Objects.equals("localhost", host)
                || "127.0.0.1".equals(host)
                || "::1".equals(host)
                || "[::1]".equals(host);
    }
}
