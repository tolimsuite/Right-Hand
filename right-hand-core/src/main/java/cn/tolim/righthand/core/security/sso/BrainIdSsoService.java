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
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import org.springframework.web.util.UriComponentsBuilder;

@Service
public class BrainIdSsoService {

    private static final String STATE_KEY_PREFIX = "auth:brainid:state:";
    private static final String CALLBACK_PATH = API_PATH + "/auth/brainid/callback";
    private static final String USER_TYPE_ADMIN = "admin";
    private static final String USER_TYPE_USER = "user";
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
        redisCache.setCacheObject(STATE_KEY_PREFIX + state, "1", properties.getStateTtlMinutes(), TimeUnit.MINUTES);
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
        if (state == null || state.isBlank() || !redisCache.deleteObject(STATE_KEY_PREFIX + state)) {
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

        SysUser user = userService.selectUserByUserName(username);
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
        return UriComponentsBuilder.fromUriString(properties.getSuccessRedirectUri())
                .queryParam("token", token)
                .build()
                .encode()
                .toUriString();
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
            if (authorizationEndpoint.isBlank() || tokenEndpoint.isBlank() || userinfoEndpoint.isBlank()) {
                throw new ServiceException(Messages.get("error.core.security.sso.brain_id_sso_service.10"));
            }
            return new OidcEndpoints(authorizationEndpoint, tokenEndpoint, userinfoEndpoint);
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

    private record OidcEndpoints(String authorizationEndpoint, String tokenEndpoint, String userinfoEndpoint) {}
}
