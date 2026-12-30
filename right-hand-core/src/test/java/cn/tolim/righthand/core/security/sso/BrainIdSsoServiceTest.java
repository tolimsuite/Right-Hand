package cn.tolim.righthand.core.security.sso;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cn.tolim.righthand.communal.core.domain.entity.SysUser;
import cn.tolim.righthand.communal.core.domain.model.LoginUser;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.core.service.TokenService;
import cn.tolim.righthand.core.service.ISysUserService;
import cn.tolim.righthand.core.web.service.LoginUserFactory;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class BrainIdSsoServiceTest {

    private static final String STATE = "state-1";
    private static final String STATE_KEY = "auth:brainid:state:" + STATE;
    private static final String SUCCESS_REDIRECT = "http://127.0.0.1:3100/";
    private static final String TOKEN = "local-session-token";
    private static final String ID_TOKEN_KEY = "auth:brainid:id-token:" + TOKEN;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final AtomicReference<String> userInfoResponse = new AtomicReference<>();
    private final AtomicReference<Map<String, Object>> idTokenClaims = new AtomicReference<>(Map.of());
    private final AtomicReference<String> issuedIdToken = new AtomicReference<>();
    private final AtomicBoolean discoveryFailure = new AtomicBoolean(false);

    private HttpServer server;
    private RedisCache redisCache;
    private ISysUserService userService;
    private LoginUserFactory loginUserFactory;
    private TokenService tokenService;
    private BrainIdSsoService service;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        String issuer = "http://127.0.0.1:" + server.getAddress().getPort();
        server.createContext("/.well-known/openid-configuration", exchange -> {
            if (discoveryFailure.get()) {
                respond(exchange, 500, "{}");
                return;
            }
            respond(
                    exchange,
                    200,
                    objectMapper.writeValueAsString(Map.of(
                            "authorization_endpoint", issuer + "/authorize",
                            "token_endpoint", issuer + "/token",
                            "userinfo_endpoint", issuer + "/userinfo",
                            "end_session_endpoint", issuer + "/connect/logout")));
        });
        server.createContext("/token", exchange -> {
            exchange.getRequestBody().readAllBytes();
            String idToken = "eyJhbGciOiJub25lIn0."
                    + Base64.getUrlEncoder()
                            .withoutPadding()
                            .encodeToString(objectMapper.writeValueAsBytes(idTokenClaims.get()))
                    + ".";
            issuedIdToken.set(idToken);
            respond(
                    exchange,
                    200,
                    objectMapper.writeValueAsString(
                            Map.of("access_token", "access-token", "id_token", idToken, "token_type", "Bearer")));
        });
        server.createContext("/userinfo", exchange -> {
            String authorization = exchange.getRequestHeaders().getFirst("Authorization");
            if (!"Bearer access-token".equals(authorization)) {
                respond(exchange, 401, "invalid token");
                return;
            }
            respond(exchange, 200, userInfoResponse.get());
        });
        server.start();

        BrainIdSsoProperties properties = new BrainIdSsoProperties();
        properties.setIssuerUri(issuer);
        properties.setClientId("test-client");
        properties.setClientSecret("test-secret");
        properties.setRedirectUri("http://127.0.0.1:8080/apis/right-hand.tolim.cn/v1/auth/brainid/callback");
        properties.setSuccessRedirectUri(SUCCESS_REDIRECT);

        redisCache = mock(RedisCache.class);
        userService = mock(ISysUserService.class);
        loginUserFactory = mock(LoginUserFactory.class);
        tokenService = mock(TokenService.class);
        when(redisCache.getCacheObject(STATE_KEY)).thenReturn("1");
        when(redisCache.deleteObject(STATE_KEY)).thenReturn(true);
        when(loginUserFactory.createLoginUser(any(SysUser.class))).thenAnswer(invocation -> {
            SysUser user = invocation.getArgument(0);
            return new LoginUser(user.getUserId(), user, Set.of());
        });
        when(tokenService.createToken(any(LoginUser.class))).thenAnswer(invocation -> {
            LoginUser loginUser = invocation.getArgument(0);
            loginUser.setToken(TOKEN);
            loginUser.setExpireTime(System.currentTimeMillis() + 30 * 60_000L);
            return TOKEN;
        });

        service = new BrainIdSsoService(
                properties, redisCache, userService, loginUserFactory, tokenService, objectMapper);
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void firstLoginProvisionsOrdinaryUserFromBrainIdProfile() {
        userInfoResponse.set(json(
                "preferred_username", "brainid-new-user",
                "user_type", "user",
                "name", "New User",
                "email", "new.user@example.local",
                "phone_number", "13800001234",
                "picture", "https://avatar.example.local/new.png",
                "gender", "female"));
        SysUser provisioned = activeUser(42L, "brainid-new-user");
        when(userService.provisionBrainIdUser(any(SysUser.class))).thenReturn(provisioned);

        String redirect = completeLogin();

        verify(userService).selectUserByUserNameIncludingDeleted("brainid-new-user");
        ArgumentCaptor<SysUser> candidateCaptor = ArgumentCaptor.forClass(SysUser.class);
        verify(userService).provisionBrainIdUser(candidateCaptor.capture());
        SysUser candidate = candidateCaptor.getValue();
        assertEquals("brainid-new-user", candidate.getUserName());
        assertEquals("New User", candidate.getNickName());
        assertEquals("new.user@example.local", candidate.getEmail());
        assertEquals("13800001234", candidate.getPhonenumber());
        assertEquals("https://avatar.example.local/new.png", candidate.getAvatar());
        assertEquals("1", candidate.getSex());
        assertNull(candidate.getUserType());
        assertNull(candidate.getRoleIds());
        assertEquals("user", provisioned.getUserType());
        assertEquals(SUCCESS_REDIRECT + "?token=" + TOKEN, redirect);
    }

    @Test
    void missingOptionalProfileClaimsDoNotBlockFirstLogin() {
        userInfoResponse.set(json("preferred_username", "minimal-user"));
        SysUser provisioned = activeUser(43L, "minimal-user");
        when(userService.provisionBrainIdUser(any(SysUser.class))).thenReturn(provisioned);

        String redirect = completeLogin();

        ArgumentCaptor<SysUser> candidateCaptor = ArgumentCaptor.forClass(SysUser.class);
        verify(userService).provisionBrainIdUser(candidateCaptor.capture());
        SysUser candidate = candidateCaptor.getValue();
        assertEquals("minimal-user", candidate.getUserName());
        assertNull(candidate.getNickName());
        assertNull(candidate.getEmail());
        assertNull(candidate.getPhonenumber());
        assertNull(candidate.getAvatar());
        assertNull(candidate.getSex());
        assertEquals("user", provisioned.getUserType());
        assertEquals(SUCCESS_REDIRECT + "?token=" + TOKEN, redirect);
    }

    @Test
    void repeatLoginDoesNotOverwriteAdministratorEditedProfileOrProvisionAgain() {
        userInfoResponse.set(json(
                "preferred_username", "existing-user",
                "user_type", "user",
                "name", "BrainID Name",
                "email", "brainid@example.local"));
        SysUser existing = activeUser(7L, "existing-user");
        existing.setNickName("Edited By Admin");
        existing.setEmail("admin.edited@example.local");
        existing.setPhonenumber("13900000000");
        when(userService.selectUserByUserNameIncludingDeleted("existing-user")).thenReturn(existing);

        String redirect = completeLogin();

        assertEquals(SUCCESS_REDIRECT + "?token=" + TOKEN, redirect);
        verify(userService, never()).provisionBrainIdUser(any(SysUser.class));
        assertEquals("Edited By Admin", existing.getNickName());
        assertEquals("admin.edited@example.local", existing.getEmail());
        assertEquals("13900000000", existing.getPhonenumber());
        assertEquals("user", existing.getUserType());
    }

    @Test
    void deletedUserCannotLoginAndIsNotRestored() {
        userInfoResponse.set(json("preferred_username", "deleted-user", "user_type", "admin"));
        SysUser deleted = activeUser(8L, "deleted-user");
        deleted.setDelFlag("2");
        when(userService.selectUserByUserNameIncludingDeleted("deleted-user")).thenReturn(deleted);

        ServiceException failure = assertThrows(ServiceException.class, this::completeLogin);

        assertEquals(Messages.get("error.core.security.sso.brain_id_sso_service.6"), failure.getMessage());
        verify(userService, never()).provisionBrainIdUser(any(SysUser.class));
        verify(loginUserFactory, never()).createLoginUser(any(SysUser.class));
        verify(tokenService, never()).createToken(any(LoginUser.class));
        assertEquals("2", deleted.getDelFlag());
    }

    @Test
    void disabledUserCannotLoginAndIsNotRestored() {
        userInfoResponse.set(json("preferred_username", "disabled-user", "user_type", "admin"));
        SysUser disabled = activeUser(9L, "disabled-user");
        disabled.setStatus("1");
        when(userService.selectUserByUserNameIncludingDeleted("disabled-user")).thenReturn(disabled);

        ServiceException failure = assertThrows(ServiceException.class, this::completeLogin);

        assertEquals(Messages.get("error.core.security.sso.brain_id_sso_service.7"), failure.getMessage());
        verify(userService, never()).provisionBrainIdUser(any(SysUser.class));
        verify(loginUserFactory, never()).createLoginUser(any(SysUser.class));
        verify(tokenService, never()).createToken(any(LoginUser.class));
        assertEquals("1", disabled.getStatus());
    }

    @Test
    void userTypeAndUsertypeClaimsAreNormalizedToAdministrator() {
        SysUser first = activeUser(50L, "claim-admin");
        when(userService.provisionBrainIdUser(any(SysUser.class))).thenReturn(first);
        userInfoResponse.set(json("preferred_username", "claim-admin", "user_type", " admin "));
        completeLogin();
        assertEquals("admin", first.getUserType());

        SysUser second = activeUser(51L, "claim-numeric");
        when(userService.provisionBrainIdUser(any(SysUser.class))).thenReturn(second);
        userInfoResponse.set(json("preferred_username", "claim-numeric", "usertype", "1"));
        completeLogin();
        assertEquals("admin", second.getUserType());

        SysUser third = activeUser(52L, "claim-id-token");
        when(userService.provisionBrainIdUser(any(SysUser.class))).thenReturn(third);
        userInfoResponse.set(json("preferred_username", "claim-id-token"));
        idTokenClaims.set(Map.of("usertype", "admin"));
        completeLogin();
        assertEquals("admin", third.getUserType());
    }

    @Test
    void completeLoginStoresIdTokenForSessionLogout() {
        userInfoResponse.set(json("preferred_username", "logout-user"));
        SysUser existing = activeUser(70L, "logout-user");
        when(userService.selectUserByUserNameIncludingDeleted("logout-user")).thenReturn(existing);

        completeLogin();

        verify(redisCache).setCacheObject(eq(ID_TOKEN_KEY), eq(issuedIdToken.get()), eq(30), eq(TimeUnit.MINUTES));
    }

    @Test
    void buildLogoutUrlUsesIdTokenHintAndValidatedReturnTo() throws Exception {
        when(redisCache.getCacheObject(ID_TOKEN_KEY)).thenReturn("id-token-hint");
        String returnTo = "http://127.0.0.1:3100/login?loggedOut=1";

        String logoutUrl = service.buildLogoutUrl(TOKEN, returnTo);

        Map<String, String> query = queryParams(logoutUrl);
        assertTrue(
                logoutUrl.startsWith("http://127.0.0.1:" + server.getAddress().getPort() + "/connect/logout?"));
        assertEquals("id-token-hint", query.get("id_token_hint"));
        assertEquals("test-client", query.get("client_id"));
        assertEquals(returnTo, query.get("post_logout_redirect_uri"));
    }

    @Test
    void buildLogoutUrlFallsBackToCentralLogoutWithoutIdToken() {
        when(redisCache.getCacheObject(ID_TOKEN_KEY)).thenReturn(null);

        String logoutUrl = service.buildLogoutUrl(TOKEN, "http://127.0.0.1:3100/login?loggedOut=1");

        assertEquals("http://127.0.0.1:" + server.getAddress().getPort() + "/connect/logout", logoutUrl);
    }

    @Test
    void buildLogoutUrlRejectsDisallowedOrFragmentedReturnTo() throws Exception {
        when(redisCache.getCacheObject(ID_TOKEN_KEY)).thenReturn("id-token-hint");

        for (String unsafe : new String[] {
            "https://evil.example/logout",
            "http://127.0.0.1:3100/login?loggedOut=1#fragment",
            "//evil.example/logout",
            "/login?loggedOut=1"
        }) {
            String logoutUrl = service.buildLogoutUrl(TOKEN, unsafe);
            assertEquals(
                    SUCCESS_REDIRECT + "login?loggedOut=1",
                    queryParams(logoutUrl).get("post_logout_redirect_uri"));
        }
    }

    @Test
    void buildLogoutUrlUsesFallbackEndpointWhenDiscoveryFails() throws Exception {
        when(redisCache.getCacheObject(ID_TOKEN_KEY)).thenReturn("id-token-hint");
        discoveryFailure.set(true);

        String logoutUrl = service.buildLogoutUrl(TOKEN, "http://127.0.0.1:3100/login?loggedOut=1");

        String issuer = "http://127.0.0.1:" + server.getAddress().getPort();
        assertTrue(logoutUrl.startsWith(issuer + "/connect/logout?"));
        assertEquals("id-token-hint", queryParams(logoutUrl).get("id_token_hint"));
    }

    @Test
    void clearLogoutTokenDeletesStoredIdToken() {
        service.clearLogoutToken(TOKEN);

        verify(redisCache).deleteObject(ID_TOKEN_KEY);
    }

    @Test
    void missingOrUnknownUserTypeClaimsDefaultToOrdinaryUser() {
        SysUser missing = activeUser(60L, "missing-type");
        when(userService.provisionBrainIdUser(any(SysUser.class))).thenReturn(missing);
        userInfoResponse.set(json("preferred_username", "missing-type"));
        completeLogin();
        assertEquals("user", missing.getUserType());

        SysUser unknown = activeUser(61L, "unknown-type");
        when(userService.provisionBrainIdUser(any(SysUser.class))).thenReturn(unknown);
        userInfoResponse.set(json("preferred_username", "unknown-type", "usertype", "owner"));
        completeLogin();
        assertEquals("user", unknown.getUserType());
    }

    private String completeLogin() {
        return service.completeLogin("test-code", STATE, mock(HttpServletRequest.class));
    }

    private static Map<String, String> queryParams(String url) {
        Map<String, String> params = new LinkedHashMap<>();
        int queryStart = url.indexOf('?');
        if (queryStart < 0) {
            return params;
        }
        for (String pair : url.substring(queryStart + 1).split("&")) {
            int separator = pair.indexOf('=');
            if (separator > 0) {
                params.put(
                        URLDecoder.decode(pair.substring(0, separator), StandardCharsets.UTF_8),
                        URLDecoder.decode(pair.substring(separator + 1), StandardCharsets.UTF_8));
            }
        }
        return params;
    }

    private String json(String... keyValues) {
        Map<String, Object> body = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            body.put(keyValues[i], keyValues[i + 1]);
        }
        try {
            return objectMapper.writeValueAsString(body);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static SysUser activeUser(Long userId, String userName) {
        SysUser user = new SysUser();
        user.setUserId(userId);
        user.setUserName(userName);
        user.setStatus("0");
        user.setDelFlag("0");
        return user;
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }
}
