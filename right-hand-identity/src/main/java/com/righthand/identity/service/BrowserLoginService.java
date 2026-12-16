package com.righthand.identity.service;

import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.identity.infrastructure.persistence.ConsumedBrowserLoginState;
import com.righthand.identity.security.BrowserLoginProperties;
import com.righthand.identity.security.IdentityProperties;
import com.righthand.support.error.DomainException;
import com.righthand.support.error.UnauthorizedException;
import com.righthand.support.error.ValidationException;
import java.net.URI;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.converter.HttpMessageConversionException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.client.endpoint.RestClientAuthorizationCodeTokenResponseClient;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrations;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestCustomizers;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.security.oauth2.core.endpoint.OAuth2AccessTokenResponse;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationExchange;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationResponse;
import org.springframework.security.oauth2.core.endpoint.PkceParameterNames;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClientException;

@Service
@ConditionalOnProperty(prefix = "right-hand.identity.browser", name = "enabled", havingValue = "true")
public class BrowserLoginService {
    private static final Logger LOG = LoggerFactory.getLogger(BrowserLoginService.class);
    private static final String LOGIN_FAILED_CODE = "BROWSER_LOGIN_FAILED";
    private static final String LOGIN_FAILED_MESSAGE = "Browser login could not be completed.";
    private static final String TOKEN_INVALID_CODE = "BROWSER_LOGIN_TOKEN_INVALID";
    private static final String TOKEN_INVALID_MESSAGE = "The browser login token is invalid.";
    private static final String STATE_INVALID_CODE = "BROWSER_LOGIN_STATE_INVALID";
    private static final String STATE_INVALID_MESSAGE = "The browser login state is invalid or expired.";
    private static final String TOKEN_TYPE = "Bearer";
    private static final int STATE_BYTES = 32;
    private static final int MAX_REDIRECT_URI_LENGTH = 512;

    private final BrowserLoginProperties properties;
    private final String issuerUri;
    private final BrowserLoginStateStore stateStore;
    private final JwtDecoder jwtDecoder;
    private final IdentityService identityService;
    private final Clock clock;
    private final SecureRandom secureRandom = new SecureRandom();
    private final RestClientAuthorizationCodeTokenResponseClient tokenResponseClient =
            new RestClientAuthorizationCodeTokenResponseClient();

    public BrowserLoginService(
            BrowserLoginProperties properties,
            IdentityProperties identityProperties,
            BrowserLoginStateStore stateStore,
            JwtDecoder jwtDecoder,
            IdentityService identityService,
            Clock clock) {
        validateConfiguration(properties, identityProperties);
        this.properties = properties;
        this.issuerUri = identityProperties.getIssuerUri();
        this.stateStore = stateStore;
        this.jwtDecoder = jwtDecoder;
        this.identityService = identityService;
        this.clock = clock;
    }

    public BrowserAuthorizationRequestResult createAuthorizationRequest() {
        ClientRegistration registration = resolveRegistration();
        String state = generateState();
        OAuth2AuthorizationRequest.Builder builder = OAuth2AuthorizationRequest.authorizationCode()
                .authorizationUri(registration.getProviderDetails().getAuthorizationUri())
                .clientId(registration.getClientId())
                .redirectUri(properties.getRedirectUri())
                .scopes(registration.getScopes())
                .state(state);
        OAuth2AuthorizationRequestCustomizers.withPkce().accept(builder);
        OAuth2AuthorizationRequest authorizationRequest = builder.build();
        String codeVerifier = authorizationRequest.getAttribute(PkceParameterNames.CODE_VERIFIER);
        if (codeVerifier == null) {
            throw new IllegalStateException("OAuth2 PKCE customization did not create a code verifier");
        }
        Instant now = clock.instant();
        Instant expiresAt = now.plusSeconds(properties.getStateTtlSeconds());
        stateStore.create(state, codeVerifier, properties.getRedirectUri(), expiresAt, now);
        return new BrowserAuthorizationRequestResult(authorizationRequest.getAuthorizationRequestUri(), expiresAt);
    }

    public BrowserLoginResult completeLogin(String code, String state) {
        ConsumedBrowserLoginState consumed = stateStore.consume(state, clock.instant())
                .orElseThrow(() -> new ValidationException(STATE_INVALID_CODE, STATE_INVALID_MESSAGE));
        ClientRegistration registration = resolveRegistration();
        OAuth2AuthorizationRequest authorizationRequest = OAuth2AuthorizationRequest.authorizationCode()
                .authorizationUri(registration.getProviderDetails().getAuthorizationUri())
                .clientId(registration.getClientId())
                .redirectUri(consumed.redirectUri())
                .scopes(registration.getScopes())
                .state(state)
                .attributes(attributes -> attributes.put(PkceParameterNames.CODE_VERIFIER, consumed.codeVerifier()))
                .build();
        OAuth2AuthorizationResponse authorizationResponse = OAuth2AuthorizationResponse.success(code)
                .redirectUri(consumed.redirectUri())
                .state(state)
                .build();
        OAuth2AuthorizationCodeGrantRequest grantRequest = new OAuth2AuthorizationCodeGrantRequest(
                registration, new OAuth2AuthorizationExchange(authorizationRequest, authorizationResponse));
        OAuth2AccessTokenResponse tokenResponse;
        try {
            tokenResponse = tokenResponseClient.getTokenResponse(grantRequest);
        } catch (OAuth2AuthorizationException | RestClientException | HttpMessageConversionException exception) {
            throw browserLoginFailed(exception);
        }
        String accessToken = tokenResponse.getAccessToken().getTokenValue();
        Jwt jwt;
        try {
            jwt = jwtDecoder.decode(accessToken);
        } catch (JwtException exception) {
            throw invalidToken(exception);
        }
        if (jwt.getExpiresAt() == null) {
            throw invalidToken();
        }
        LocalPrincipal principal;
        try {
            principal = identityService.resolvePrincipal(jwt);
        } catch (UnauthorizedException exception) {
            throw invalidToken(exception);
        }
        LOG.info("Browser login succeeded event=BROWSER_LOGIN_SUCCEEDED userId={}", principal.id());
        return new BrowserLoginResult(accessToken, TOKEN_TYPE, jwt.getExpiresAt());
    }

    @Scheduled(
            fixedDelayString = "${right-hand.identity.browser.state-cleanup-interval-ms:60000}",
            initialDelayString = "${right-hand.identity.browser.state-cleanup-interval-ms:60000}")
    public void purgeExpiredStates() {
        int removed = stateStore.deleteExpired(clock.instant());
        if (removed > 0) {
            LOG.info("Browser login state cleanup completed removedStates={}", removed);
        }
    }

    private ClientRegistration resolveRegistration() {
        ClientRegistration.Builder builder;
        try {
            builder = ClientRegistrations.fromOidcIssuerLocation(issuerUri)
                    .clientId(properties.getClientId())
                    .redirectUri(properties.getRedirectUri())
                    .scope(properties.getScopes());
        } catch (IllegalArgumentException | IllegalStateException exception) {
            throw browserLoginFailed(exception);
        }
        if (StringUtils.hasText(properties.getClientSecret())) {
            builder.clientSecret(properties.getClientSecret())
                    .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_POST);
        } else {
            builder.clientAuthenticationMethod(ClientAuthenticationMethod.NONE);
        }
        ClientRegistration registration;
        try {
            registration = builder.build();
        } catch (IllegalArgumentException | IllegalStateException exception) {
            throw browserLoginFailed(exception);
        }
        requireDiscoveredEndpoint(registration.getProviderDetails().getAuthorizationUri());
        requireDiscoveredEndpoint(registration.getProviderDetails().getTokenUri());
        return registration;
    }

    private String generateState() {
        byte[] bytes = new byte[STATE_BYTES];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static void requireDiscoveredEndpoint(String value) {
        if (!StringUtils.hasText(value)) {
            throw browserLoginFailed();
        }
        URI uri;
        try {
            uri = URI.create(value);
        } catch (IllegalArgumentException exception) {
            throw browserLoginFailed(exception);
        }
        if (uri.getHost() == null || uri.getRawUserInfo() != null || uri.getRawFragment() != null
                || !isAllowedEndpointScheme(uri)) {
            throw browserLoginFailed();
        }
    }

    private static void validateConfiguration(
            BrowserLoginProperties properties, IdentityProperties identityProperties) {
        if (properties.getStateTtlSeconds() <= 0) {
            throw new IllegalStateException("right-hand.identity.browser.state-ttl-seconds must be positive: "
                    + properties.getStateTtlSeconds());
        }
        if (properties.getStateCleanupIntervalMs() <= 0) {
            throw new IllegalStateException("right-hand.identity.browser.state-cleanup-interval-ms must be positive: "
                    + properties.getStateCleanupIntervalMs());
        }
        if (!StringUtils.hasText(properties.getClientId())) {
            throw new IllegalStateException("right-hand.identity.browser.client-id must be configured");
        }
        if (!StringUtils.hasText(properties.getRedirectUri())) {
            throw new IllegalStateException("right-hand.identity.browser.redirect-uri must be configured");
        }
        if (properties.getRedirectUri().length() > MAX_REDIRECT_URI_LENGTH) {
            throw new IllegalStateException("right-hand.identity.browser.redirect-uri must not exceed "
                    + MAX_REDIRECT_URI_LENGTH + " characters");
        }
        URI redirectUri = parseUri(properties.getRedirectUri(), "right-hand.identity.browser.redirect-uri");
        if (redirectUri.getHost() == null || redirectUri.getRawUserInfo() != null
                || redirectUri.getRawFragment() != null
                || !("https".equalsIgnoreCase(redirectUri.getScheme())
                        || "http".equalsIgnoreCase(redirectUri.getScheme()))) {
            throw new IllegalStateException("right-hand.identity.browser.redirect-uri must be an absolute http or https URI "
                    + "without user info or fragment: "
                    + properties.getRedirectUri());
        }
        URI issuerUri = parseUri(identityProperties.getIssuerUri(), "right-hand.identity.issuer-uri");
        if (issuerUri.getHost() == null
                || issuerUri.getRawUserInfo() != null
                || issuerUri.getRawFragment() != null
                || !isAllowedEndpointScheme(issuerUri)) {
            throw new IllegalStateException("right-hand.identity.issuer-uri must use https unless it targets a loopback host: "
                    + identityProperties.getIssuerUri());
        }
        List<String> scopes = properties.getScopes();
        if (scopes == null || scopes.isEmpty()) {
            throw new IllegalStateException("right-hand.identity.browser.scopes must not be empty");
        }
        for (String scope : scopes) {
            if (!StringUtils.hasText(scope) || scope.chars().anyMatch(Character::isWhitespace)) {
                throw new IllegalStateException("right-hand.identity.browser.scopes contains an invalid scope: " + scope);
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
        if ("https".equalsIgnoreCase(uri.getScheme())) {
            return true;
        }
        return "http".equalsIgnoreCase(uri.getScheme()) && isLoopbackHost(uri.getHost());
    }

    private static boolean isLoopbackHost(String host) {
        return "localhost".equalsIgnoreCase(host)
                || "127.0.0.1".equals(host)
                || "::1".equals(host)
                || "[::1]".equals(host);
    }

    private static DomainException browserLoginFailed() {
        return new DomainException(LOGIN_FAILED_CODE, LOGIN_FAILED_MESSAGE);
    }

    private static DomainException browserLoginFailed(Throwable cause) {
        return new DomainException(LOGIN_FAILED_CODE, LOGIN_FAILED_MESSAGE, cause);
    }

    private static DomainException invalidToken() {
        return new DomainException(TOKEN_INVALID_CODE, TOKEN_INVALID_MESSAGE);
    }

    private static DomainException invalidToken(Throwable cause) {
        return new DomainException(TOKEN_INVALID_CODE, TOKEN_INVALID_MESSAGE, cause);
    }
}
