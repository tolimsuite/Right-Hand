package cn.tolim.righthand.core.security.sso;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.communal.core.domain.entity.SysUser;
import cn.tolim.righthand.communal.core.domain.model.LoginUser;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.core.service.TokenService;
import cn.tolim.righthand.core.service.ISysUserService;
import cn.tolim.righthand.core.web.service.LoginUserFactory;
import cn.tolim.righthand.support.enums.UserStatus;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import org.springframework.web.util.UriComponentsBuilder;

@Service
public class BrainIdSsoService {

    private static final Logger log = LoggerFactory.getLogger(BrainIdSsoService.class);
    private static final String STATE_KEY_PREFIX = "auth:brainid:state:";
    private static final String ID_TOKEN_KEY_PREFIX = "auth:brainid:id-token:";
    private static final String CALLBACK_PATH = API_PATH + "/auth/brainid/callback";
    private static final String USER_TYPE_ADMIN = "admin";
    private static final String USER_TYPE_USER = "user";
    private static final int DEFAULT_ID_TOKEN_TTL_MINUTES = 30;
    private static final long MAX_ID_TOKEN_TTL_MINUTES = 30L * 24 * 60;
    private static final Duration HTTP_TIMEOUT = Duration.ofSeconds(10);

    private final BrainIdSsoProperties properties;
    private final RedisCache redisCache;
    private final ISysUserService userService;
    private final LoginUserFactory userDetailsService;
    private final TokenService tokenService;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient =
            HttpClient.newBuilder().connectTimeout(HTTP_TIMEOUT).build();

    public BrainIdSsoService(
            BrainIdSsoProperties properties,
            RedisCache redisCache,
            ISysUserService userService,
            LoginUserFactory userDetailsService,
            TokenService tokenService,
            ObjectMapper objectMapper) {
        this.properties = properties;
        this.redisCache = redisCache;
        this.userService = userService;
        this.userDetailsService = userDetailsService;
        this.tokenService = tokenService;
        this.objectMapper = objectMapper;
    }

    public String buildAuthorizationUrl(HttpServletRequest request) {
        OidcEndpoints endpoints = resolveEndpoints();
        String state = UUID.randomUUID().toString().replace("-", "");
        String returnTo = resolveAllowedReturnTo(request);
        redisCache.setCacheObject(
                STATE_KEY_PREFIX + state,
                returnTo == null ? "1" : returnTo,
                properties.getStateTtlMinutes(),
                TimeUnit.MINUTES);
        return UriComponentsBuilder.fromUriString(endpoints.authorizationEndpoint())
                .queryParam("response_type", "code")
                .queryParam("client_id", properties.getClientId())
                .queryParam("redirect_uri", resolveRedirectUri(request))
                .queryParam("scope", properties.getScopes())
                .queryParam("state", state)
                .build()
                .encode()
                .toUriString();
    }

    public String completeLogin(String code, String state, HttpServletRequest request) {
        String stateValue =
                state == null || state.isBlank() ? null : redisCache.getCacheObject(STATE_KEY_PREFIX + state);
        if (stateValue == null || !redisCache.deleteObject(STATE_KEY_PREFIX + state)) {
            throw new ServiceException(Messages.get("error.core.security.sso.brain_id_sso_service.1"));
        }
        if (code == null || code.isBlank()) {
            throw new ServiceException(Messages.get("error.core.security.sso.brain_id_sso_service.2"));
        }

        OidcEndpoints endpoints = resolveEndpoints();
        String redirectUri = resolveRedirectUri(request);
        JsonNode tokenResponse = exchangeCode(endpoints.tokenEndpoint(), code, redirectUri);
        String accessToken = text(tokenResponse, "access_token");
        if (accessToken.isBlank()) {
            throw new ServiceException(Messages.get("error.core.security.sso.brain_id_sso_service.3"));
        }

        JsonNode userInfo = fetchUserInfo(endpoints.userinfoEndpoint(), accessToken);
        JsonNode fallbackClaims = decodeIdTokenClaims(text(tokenResponse, "id_token"));
        String username = firstText(userInfo, "preferred_username", "username");
        if (username.isBlank()) {
            username = firstText(fallbackClaims, "preferred_username", "username");
        }
        if (username.isBlank()) {
            throw new ServiceException(Messages.get("error.core.security.sso.brain_id_sso_service.4"));
        }

        String userType = firstText(userInfo, "user_type", "usertype");
        if (userType.isBlank()) {
            userType = firstText(fallbackClaims, "user_type", "usertype");
        }

        SysUser user = userService.selectUserByUserNameIncludingDeleted(username);
        if (user == null) {
            user = userService.provisionBrainIdUser(buildProvisionCandidate(username, userInfo, fallbackClaims));
        }
        if (user == null) {
            throw new ServiceException(Messages.get("error.core.security.sso.brain_id_sso_service.5"));
        }
        if (UserStatus.DELETED.getCode().equals(user.getDelFlag())) {
            throw new ServiceException(Messages.get("error.core.security.sso.brain_id_sso_service.6"));
        }
        if (UserStatus.DISABLE.getCode().equals(user.getStatus())) {
            throw new ServiceException(Messages.get("error.core.security.sso.brain_id_sso_service.7"));
        }
        user.setUserType(normalizeUserType(userType));
        LoginUser loginUser = (LoginUser) userDetailsService.createLoginUser(user);
        String token = tokenService.createToken(loginUser);
        storeIdToken(loginUser, text(tokenResponse, "id_token"));
        String redirectTarget = "1".equals(stateValue) ? properties.getSuccessRedirectUri() : stateValue;
        String separator = redirectTarget.contains("?") ? "&" : "?";
        return redirectTarget + separator + "token=" + URLEncoder.encode(token, StandardCharsets.UTF_8);
    }

    /** Builds the BrainID end-session URL for the current RightHand session, degrading to central logout when needed. */
    public String buildLogoutUrl(String sessionToken, String requestedReturnTo) {
        String returnTo = resolveLogoutReturnTo(requestedReturnTo);
        String idToken = readIdToken(sessionToken);
        String endpoint = resolveEndSessionEndpoint();
        if (!hasText(endpoint)) {
            return "";
        }
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(endpoint);
        if (hasText(idToken)) {
            builder.queryParam("id_token_hint", idToken);
            if (hasText(properties.getClientId())) {
                builder.queryParam("client_id", properties.getClientId());
            }
            if (hasText(returnTo)) {
                builder.queryParam("post_logout_redirect_uri", returnTo);
            }
        }
        return builder.build().encode().toUriString();
    }

    public void clearLogoutToken(String sessionToken) {
        if (!hasText(sessionToken)) {
            return;
        }
        try {
            redisCache.deleteObject(ID_TOKEN_KEY_PREFIX + sessionToken);
        } catch (RuntimeException e) {
            log.warn(Messages.get("log.core.security.sso.brain_id_sso_service.3"), e);
        }
    }

    private void storeIdToken(LoginUser loginUser, String idToken) {
        if (!hasText(loginUser.getToken()) || !hasText(idToken)) {
            return;
        }
        try {
            redisCache.setCacheObject(
                    ID_TOKEN_KEY_PREFIX + loginUser.getToken(),
                    idToken.trim(),
                    Math.toIntExact(resolveIdTokenTtlMinutes(loginUser)),
                    TimeUnit.MINUTES);
        } catch (RuntimeException e) {
            log.warn(Messages.get("log.core.security.sso.brain_id_sso_service.1"), e);
        }
    }

    private long resolveIdTokenTtlMinutes(LoginUser loginUser) {
        Long expireTime = loginUser.getExpireTime();
        if (expireTime == null) {
            return DEFAULT_ID_TOKEN_TTL_MINUTES;
        }
        long remainingMinutes = Math.max(1L, (expireTime - System.currentTimeMillis() + 59_999L) / 60_000L);
        return Math.min(remainingMinutes, MAX_ID_TOKEN_TTL_MINUTES);
    }

    private String readIdToken(String sessionToken) {
        if (!hasText(sessionToken)) {
            return "";
        }
        try {
            Object value = redisCache.getCacheObject(ID_TOKEN_KEY_PREFIX + sessionToken);
            return value == null ? "" : String.valueOf(value).trim();
        } catch (RuntimeException e) {
            log.warn(Messages.get("log.core.security.sso.brain_id_sso_service.1"), e);
            return "";
        }
    }

    private String resolveEndSessionEndpoint() {
        String fallback = fallbackEndSessionEndpoint();
        String issuer = trimTrailingSlash(properties.getIssuerUri());
        if (issuer.isBlank()
                || properties.getClientId().isBlank()
                || properties.getClientSecret().isBlank()) {
            return fallback;
        }
        try {
            OidcEndpoints endpoints = resolveEndpoints();
            if (isValidHttpEndpoint(endpoints.endSessionEndpoint())) {
                return endpoints.endSessionEndpoint();
            }
            return fallback;
        } catch (ServiceException e) {
            log.warn(Messages.get("log.core.security.sso.brain_id_sso_service.2"));
            return fallback;
        }
    }

    private String fallbackEndSessionEndpoint() {
        String origin = originOf(properties.getIssuerUri());
        return origin == null ? "" : origin + "/connect/logout";
    }

    private String resolveLogoutReturnTo(String rawReturnTo) {
        if (hasText(rawReturnTo)) {
            String candidate = rawReturnTo.trim();
            if (isAllowedPostLogoutReturnTo(candidate)) {
                return candidate;
            }
        }
        String origin = defaultReturnOrigin();
        return origin == null ? "" : origin + "/login?loggedOut=1";
    }

    private boolean isAllowedPostLogoutReturnTo(String candidate) {
        if (candidate.indexOf('\\') >= 0 || candidate.indexOf('\r') >= 0 || candidate.indexOf('\n') >= 0) {
            return false;
        }
        try {
            URI target = new URI(candidate);
            String origin = normalizedOrigin(target);
            if (origin == null
                    || target.getRawFragment() != null
                    || !allowedReturnOrigins().contains(origin)) {
                return false;
            }
            String path = target.getRawPath();
            return path == null || path.isEmpty() || path.startsWith("/");
        } catch (URISyntaxException e) {
            return false;
        }
    }

    private String defaultReturnOrigin() {
        String origin = originOf(properties.getSuccessRedirectUri());
        if (origin != null) {
            return origin;
        }
        for (String allowedOrigin : properties.getAllowedRedirectOrigins()) {
            origin = originOf(allowedOrigin);
            if (origin != null) {
                return origin;
            }
        }
        return originOf(properties.getRedirectUri());
    }

    private String originOf(String value) {
        if (!hasText(value)) {
            return null;
        }
        try {
            return normalizedOrigin(new URI(value.trim()));
        } catch (URISyntaxException e) {
            return null;
        }
    }

    private boolean isValidHttpEndpoint(String value) {
        if (!hasText(value)) {
            return false;
        }
        try {
            URI uri = new URI(value.trim());
            return normalizedOrigin(uri) != null && uri.getRawFragment() == null;
        } catch (URISyntaxException e) {
            return false;
        }
    }

    /** Accepts a post-login URL only when its exact origin is explicitly allowed; otherwise uses the default target. */
    private String resolveAllowedReturnTo(HttpServletRequest request) {
        String raw = request.getParameter("returnTo");
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            URI target = new URI(raw.trim());
            String origin = normalizedOrigin(target);
            if (origin == null
                    || target.getRawFragment() != null
                    || !allowedReturnOrigins().contains(origin)) {
                return null;
            }
            return raw.trim();
        } catch (URISyntaxException e) {
            return null;
        }
    }

    private Set<String> allowedReturnOrigins() {
        Set<String> origins = new HashSet<>();
        addOrigin(origins, properties.getSuccessRedirectUri());
        for (String origin : properties.getAllowedRedirectOrigins()) {
            addOrigin(origins, origin);
        }
        return origins;
    }

    private void addOrigin(Set<String> origins, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        try {
            String origin = normalizedOrigin(new URI(value.trim()));
            if (origin != null) {
                origins.add(origin);
            }
        } catch (URISyntaxException ignored) {
            // Invalid configured origins are ignored rather than widening the allowlist.
        }
    }

    private String normalizedOrigin(URI uri) {
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (scheme == null || host == null || uri.getRawUserInfo() != null) {
            return null;
        }
        scheme = scheme.toLowerCase(Locale.ROOT);
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            return null;
        }
        int port = uri.getPort();
        if ((("http".equals(scheme) && port == 80) || ("https".equals(scheme) && port == 443))) {
            port = -1;
        }
        return scheme + "://" + host.toLowerCase(Locale.ROOT) + (port >= 0 ? ":" + port : "");
    }

    private OidcEndpoints resolveEndpoints() {
        String issuer = trimTrailingSlash(properties.getIssuerUri());
        if (issuer.isBlank()
                || properties.getClientId().isBlank()
                || properties.getClientSecret().isBlank()) {
            throw new ServiceException(Messages.get("error.core.security.sso.brain_id_sso_service.8"));
        }
        String discoveryUri = issuer + "/.well-known/openid-configuration";
        HttpRequest request = HttpRequest.newBuilder(URI.create(discoveryUri))
                .timeout(HTTP_TIMEOUT)
                .header("Accept", "application/json")
                .GET()
                .build();
        try {
            HttpResponse<String> response =
                    httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new ServiceException(Messages.get("error.core.security.sso.brain_id_sso_service.9"));
            }
            JsonNode discovery = objectMapper.readTree(response.body());
            String authorizationEndpoint = text(discovery, "authorization_endpoint");
            String tokenEndpoint = text(discovery, "token_endpoint");
            String userinfoEndpoint = text(discovery, "userinfo_endpoint");
            String endSessionEndpoint = text(discovery, "end_session_endpoint");
            if (authorizationEndpoint.isBlank() || tokenEndpoint.isBlank() || userinfoEndpoint.isBlank()) {
                throw new ServiceException(Messages.get("error.core.security.sso.brain_id_sso_service.10"));
            }
            return new OidcEndpoints(authorizationEndpoint, tokenEndpoint, userinfoEndpoint, endSessionEndpoint);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServiceException(Messages.get("error.core.security.sso.brain_id_sso_service.11"));
        } catch (IOException e) {
            throw new ServiceException(Messages.get("error.core.security.sso.brain_id_sso_service.9"));
        }
    }

    private JsonNode exchangeCode(String tokenEndpoint, String code, String redirectUri) {
        String credentials = Base64.getEncoder()
                .encodeToString((properties.getClientId() + ":" + properties.getClientSecret())
                        .getBytes(StandardCharsets.UTF_8));
        String body =
                "grant_type=authorization_code" + "&code=" + encode(code) + "&redirect_uri=" + encode(redirectUri);
        HttpRequest request = HttpRequest.newBuilder(URI.create(tokenEndpoint))
                .timeout(HTTP_TIMEOUT)
                .header("Authorization", "Basic " + credentials)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        try {
            HttpResponse<String> response =
                    httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new ServiceException(Messages.get("error.core.security.sso.brain_id_sso_service.12"));
            }
            return objectMapper.readTree(response.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServiceException(Messages.get("error.core.security.sso.brain_id_sso_service.13"));
        } catch (IOException e) {
            throw new ServiceException(Messages.get("error.core.security.sso.brain_id_sso_service.12"));
        }
    }

    private JsonNode fetchUserInfo(String userinfoEndpoint, String accessToken) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(userinfoEndpoint))
                .timeout(HTTP_TIMEOUT)
                .header("Authorization", "Bearer " + accessToken)
                .header("Accept", "application/json")
                .GET()
                .build();
        try {
            HttpResponse<String> response =
                    httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new ServiceException(Messages.get("error.core.security.sso.brain_id_sso_service.14"));
            }
            return objectMapper.readTree(response.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServiceException(Messages.get("error.core.security.sso.brain_id_sso_service.15"));
        } catch (IOException e) {
            throw new ServiceException(Messages.get("error.core.security.sso.brain_id_sso_service.14"));
        }
    }

    private JsonNode decodeIdTokenClaims(String idToken) {
        if (idToken.isBlank()) {
            return objectMapper.createObjectNode();
        }
        try {
            String[] parts = idToken.split("\\.");
            if (parts.length < 2) {
                return objectMapper.createObjectNode();
            }
            byte[] decoded = Base64.getUrlDecoder().decode(parts[1]);
            return objectMapper.readTree(decoded);
        } catch (IOException | IllegalArgumentException e) {
            return objectMapper.createObjectNode();
        }
    }

    private String resolveRedirectUri(HttpServletRequest request) {
        if (hasText(properties.getRedirectUri())) {
            return properties.getRedirectUri().trim();
        }
        return ServletUriComponentsBuilder.fromContextPath(request)
                .path(CALLBACK_PATH)
                .toUriString();
    }

    private static String normalizeUserType(String userType) {
        if (userType == null) {
            return USER_TYPE_USER;
        }
        String value = userType.trim();
        if (USER_TYPE_ADMIN.equalsIgnoreCase(value) || "1".equals(value)) {
            return USER_TYPE_ADMIN;
        }
        return USER_TYPE_USER;
    }

    private static SysUser buildProvisionCandidate(String username, JsonNode userInfo, JsonNode fallbackClaims) {
        SysUser candidate = new SysUser();
        candidate.setUserName(username);
        candidate.setNickName(optionalText(userInfo, fallbackClaims, "nickname", "nick_name", "name"));
        candidate.setEmail(optionalText(userInfo, fallbackClaims, "email"));
        candidate.setPhonenumber(optionalText(userInfo, fallbackClaims, "phone_number", "phonenumber"));
        candidate.setAvatar(optionalText(userInfo, fallbackClaims, "picture", "avatar"));
        candidate.setSex(normalizeSex(optionalText(userInfo, fallbackClaims, "gender", "sex")));
        return candidate;
    }

    private static String optionalText(JsonNode primary, JsonNode fallback, String... fields) {
        String value = firstText(primary, fields);
        if (value.isBlank()) {
            value = firstText(fallback, fields);
        }
        return value.isBlank() ? null : value.trim();
    }

    private static String normalizeSex(String value) {
        if (value == null) {
            return null;
        }
        return switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "0", "male", "m" -> "0";
            case "1", "female", "f" -> "1";
            case "2", "unknown" -> "2";
            default -> null;
        };
    }

    private static String firstText(JsonNode node, String... fields) {
        for (String field : fields) {
            String value = text(node, field);
            if (!value.isBlank()) {
                return value;
            }
        }
        return "";
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? "" : value.asText("");
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String trimTrailingSlash(String value) {
        String result = value == null ? "" : value.trim();
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    private record OidcEndpoints(
            String authorizationEndpoint, String tokenEndpoint, String userinfoEndpoint, String endSessionEndpoint) {}
}
