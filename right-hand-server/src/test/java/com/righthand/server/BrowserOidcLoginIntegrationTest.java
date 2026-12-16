package com.righthand.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.identity.security.BrowserLoginProperties;
import com.righthand.identity.service.BrowserLoginService;
import com.righthand.server.endpoint.BrowserAuthController;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.RequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class BrowserOidcLoginIntegrationTest {
    private static final String CLIENT_ID = "rh-browser-client";
    private static final String CLIENT_SECRET = "rh-browser-client-secret";
    private static final String REDIRECT_URI = "https://app.righthand.test/auth/browser/callback";
    private static final String ACCESS_TOKEN = "issued-access-token";
    private static final String AUTHORIZATION_CODE = "browser-authorization-code";
    private static final String STATE_INVALID_MESSAGE = "The browser login state is invalid or expired.";
    private static final AtomicInteger DISCOVERY_REQUESTS = new AtomicInteger();
    private static final AtomicInteger TOKEN_REQUESTS = new AtomicInteger();
    private static final AtomicReference<TokenResponse> TOKEN_BEHAVIOR =
            new AtomicReference<>(successToken(ACCESS_TOKEN));
    private static final AtomicReference<RecordedTokenRequest> LAST_TOKEN_REQUEST = new AtomicReference<>();
    private static final AtomicReference<String> DISCOVERY_RESPONSE = new AtomicReference<>();
    private static final HttpServer IDENTITY_SERVER = startIdentityServer();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private BrowserLoginService browserLoginService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @DynamicPropertySource
    static void browserLoginProperties(DynamicPropertyRegistry registry) {
        registry.add("right-hand.identity.issuer-uri", BrowserOidcLoginIntegrationTest::issuerUri);
        registry.add("right-hand.identity.browser.enabled", () -> "true");
        registry.add("right-hand.identity.browser.client-id", () -> CLIENT_ID);
        registry.add("right-hand.identity.browser.client-secret", () -> CLIENT_SECRET);
        registry.add("right-hand.identity.browser.redirect-uri", () -> REDIRECT_URI);
        registry.add("right-hand.identity.browser.scopes", () -> "openid,profile,email");
        registry.add("right-hand.identity.browser.state-ttl-seconds", () -> "300");
        registry.add("right-hand.identity.browser.state-cleanup-interval-ms", () -> "60000");
    }

    @BeforeEach
    void resetBrowserLoginState() {
        jdbcTemplate.update("delete from rh_browser_login_state");
        DISCOVERY_REQUESTS.set(0);
        TOKEN_REQUESTS.set(0);
        TOKEN_BEHAVIOR.set(successToken(ACCESS_TOKEN));
        LAST_TOKEN_REQUEST.set(null);
        DISCOVERY_RESPONSE.set(null);
    }

    @AfterAll
    static void stopIdentityServer() {
        IDENTITY_SERVER.stop(0);
    }

    @Test
    void authorizationRequestBuildsPkceUrlFromDiscoveryAndPersistsState() throws Exception {
        Instant before = Instant.now();
        StartedLogin login = startLogin();
        Instant after = Instant.now();

        assertThat(login.authorizationUrl()).startsWith(issuerUri() + "/oauth2/authorize?");
        assertThat(login.parameters())
                .containsEntry("response_type", "code")
                .containsEntry("client_id", CLIENT_ID)
                .containsEntry("redirect_uri", REDIRECT_URI)
                .containsEntry("scope", "openid profile email")
                .containsEntry("state", login.state())
                .containsEntry("code_challenge_method", "S256");
        assertThat(login.state()).matches("[A-Za-z0-9_-]{43,128}");
        String codeVerifier = codeVerifier(login.state());
        assertThat(codeVerifier).matches("[A-Za-z0-9._~-]{43,128}");
        assertThat(login.parameters().get("code_challenge")).isEqualTo(s256(codeVerifier));
        assertThat(login.parameters().get("code_challenge")).isNotEqualTo(codeVerifier);
        assertThat(redirectUri(login.state())).isEqualTo(REDIRECT_URI);
        assertThat(consumedAt(login.state())).isNull();
        Instant expiresAt = Instant.parse(login.expiresAtText());
        assertThat(expiresAt).isEqualTo(stateExpiresAt(login.state()));
        assertThat(expiresAt).isBetween(before.plusSeconds(295), after.plusSeconds(305));
        assertThat(login.responseBody()).doesNotContain(codeVerifier, CLIENT_SECRET, "code_verifier");
        assertThat(DISCOVERY_REQUESTS.get()).isPositive();
    }

    @Test
    void authorizationRequestsIssueUniqueStateAndVerifier() throws Exception {
        StartedLogin first = startLogin();
        StartedLogin second = startLogin();

        assertThat(second.state()).isNotEqualTo(first.state());
        assertThat(codeVerifier(second.state())).isNotEqualTo(codeVerifier(first.state()));
        Integer rows = jdbcTemplate.queryForObject(
                "select count(*) from rh_browser_login_state where consumed_at is null", Integer.class);
        assertThat(rows).isEqualTo(2);
    }

    @Test
    void authorizationRequestUsesConfiguredRedirectUriOnly() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/browser/authorization-requests")
                        .queryParam("redirect_uri", "https://attacker.example/callback")
                        .queryParam("redirectUri", "https://attacker.example/callback")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"redirect_uri\":\"https://attacker.example/callback\","
                                + "\"redirectUri\":\"https://attacker.example/callback\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String authorizationUrl =
                JsonPath.read(result.getResponse().getContentAsString(), "$.authorizationUrl");
        Map<String, String> parameters = queryParameters(authorizationUrl);
        assertThat(parameters).containsEntry("redirect_uri", REDIRECT_URI);
        assertThat(authorizationUrl).doesNotContain("attacker.example");
        assertThat(redirectUri(parameters.get("state"))).isEqualTo(REDIRECT_URI);
    }

    @Test
    void callbackExchangesCodeWithPkceAndReturnsValidatedAccessToken() throws Exception {
        StartedLogin login = startLogin();
        String codeVerifier = codeVerifier(login.state());
        Instant expiration = Instant.now().plusSeconds(600).truncatedTo(ChronoUnit.SECONDS);
        String subject = "browser-user-" + UUID.randomUUID();
        TOKEN_BEHAVIOR.set(successToken(ACCESS_TOKEN));
        when(jwtDecoder.decode(ACCESS_TOKEN)).thenReturn(jwt(ACCESS_TOKEN, subject, expiration));

        MvcResult result = mockMvc.perform(get("/api/v1/auth/browser/callback")
                        .queryParam("code", AUTHORIZATION_CODE)
                        .queryParam("state", login.state()))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.accessToken").value(ACCESS_TOKEN))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresAt").isNotEmpty())
                .andReturn();
        String responseBody = result.getResponse().getContentAsString();
        Map<String, Object> response = JsonPath.read(responseBody, "$");
        assertThat(response.keySet()).containsExactlyInAnyOrder("accessToken", "tokenType", "expiresAt");
        assertThat(Instant.parse((String) response.get("expiresAt"))).isEqualTo(expiration);
        assertThat(responseBody)
                .doesNotContain(codeVerifier, CLIENT_SECRET, AUTHORIZATION_CODE, login.state())
                .doesNotContain("refresh_token", "id_token");

        RecordedTokenRequest tokenRequest = LAST_TOKEN_REQUEST.get();
        assertThat(tokenRequest.method()).isEqualTo("POST");
        assertThat(tokenRequest.contentType()).startsWith(MediaType.APPLICATION_FORM_URLENCODED_VALUE);
        assertThat(tokenRequest.formParameters())
                .containsEntry("grant_type", "authorization_code")
                .containsEntry("code", AUTHORIZATION_CODE)
                .containsEntry("redirect_uri", REDIRECT_URI)
                .containsEntry("client_id", CLIENT_ID)
                .containsEntry("client_secret", CLIENT_SECRET)
                .containsEntry("code_verifier", codeVerifier);
        assertThat(consumedAt(login.state())).isNotNull();
        Integer localUsers = jdbcTemplate.queryForObject(
                "select count(*) from rh_identity_user where issuer = ? and subject = ?",
                Integer.class,
                issuerUri(),
                subject);
        assertThat(localUsers).isEqualTo(1);
    }

    @Test
    void callbackRejectsReplayedState() throws Exception {
        StartedLogin login = startLogin();
        String subject = "browser-replay-" + UUID.randomUUID();
        when(jwtDecoder.decode(ACCESS_TOKEN))
                .thenReturn(jwt(ACCESS_TOKEN, subject, Instant.now().plusSeconds(600)));

        mockMvc.perform(callback(login.state())).andExpect(status().isOk());
        mockMvc.perform(callback(login.state()))
                .andExpect(status().isBadRequest())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.code").value("BROWSER_LOGIN_STATE_INVALID"))
                .andExpect(jsonPath("$.message").value(STATE_INVALID_MESSAGE))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors").isArray());
        assertThat(TOKEN_REQUESTS.get()).isEqualTo(1);
    }

    @Test
    void insecureDiscoveredEndpointsAreRejected() throws Exception {
        String issuer = issuerUri();
        DISCOVERY_RESPONSE.set(discoveryDocument(
                issuer, "http://identity.example/oauth2/authorize", issuer + "/oauth2/token"));

        mockMvc.perform(post("/api/v1/auth/browser/authorization-requests"))
                .andExpect(status().isBadRequest())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.code").value("BROWSER_LOGIN_FAILED"));
        assertThat(DISCOVERY_REQUESTS.get()).isPositive();
    }

    @Test
    void expiredStateIsRejectedAndPurged() throws Exception {
        StartedLogin login = startLogin();
        jdbcTemplate.update(
                "update rh_browser_login_state set expires_at = ? where state = ?",
                Timestamp.from(Instant.now().minusSeconds(1)),
                login.state());

        mockMvc.perform(callback(login.state()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BROWSER_LOGIN_STATE_INVALID"));
        assertThat(TOKEN_REQUESTS.get()).isZero();
        assertThat(consumedAt(login.state())).isNull();

        browserLoginService.purgeExpiredStates();

        Integer remaining = jdbcTemplate.queryForObject(
                "select count(*) from rh_browser_login_state where state = ?", Integer.class, login.state());
        assertThat(remaining).isZero();
    }

    @Test
    void callbackRejectsMissingCodeOrState() throws Exception {
        mockMvc.perform(get("/api/v1/auth/browser/callback"))
                .andExpect(status().isBadRequest())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.code").value("BROWSER_LOGIN_INVALID_REQUEST"));
        mockMvc.perform(get("/api/v1/auth/browser/callback").queryParam("code", AUTHORIZATION_CODE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BROWSER_LOGIN_INVALID_REQUEST"));
        mockMvc.perform(get("/api/v1/auth/browser/callback").queryParam("state", "some-state"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BROWSER_LOGIN_INVALID_REQUEST"));
        mockMvc.perform(get("/api/v1/auth/browser/callback")
                        .queryParam("code", " ").queryParam("state", "some-state"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BROWSER_LOGIN_INVALID_REQUEST"));
        assertThat(TOKEN_REQUESTS.get()).isZero();
    }

    @Test
    void upstreamTokenErrorReturnsStableFailureAndConsumesState() throws Exception {
        StartedLogin login = startLogin();
        TOKEN_BEHAVIOR.set(new TokenResponse(
                400,
                MediaType.APPLICATION_JSON_VALUE,
                "{\"error\":\"invalid_grant\",\"error_description\":\"upstream-sensitive-detail\"}"));

        MvcResult result = mockMvc.perform(callback(login.state()))
                .andExpect(status().isBadRequest())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.code").value("BROWSER_LOGIN_FAILED"))
                .andExpect(jsonPath("$.message").value("Browser login could not be completed."))
                .andReturn();
        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("upstream-sensitive-detail", "invalid_grant", AUTHORIZATION_CODE);
        assertThat(consumedAt(login.state())).isNotNull();

        mockMvc.perform(callback(login.state()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BROWSER_LOGIN_STATE_INVALID"));
        assertThat(TOKEN_REQUESTS.get()).isEqualTo(1);
    }

    @Test
    void rejectedAccessTokenReturnsStableTokenFailureAndConsumesState() throws Exception {
        StartedLogin login = startLogin();
        String rejectedToken = "rejected-access-token";
        TOKEN_BEHAVIOR.set(successToken(rejectedToken));
        when(jwtDecoder.decode(rejectedToken)).thenThrow(new BadJwtException("upstream-jwt-detail"));

        MvcResult result = mockMvc.perform(callback(login.state()))
                .andExpect(status().isBadRequest())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.code").value("BROWSER_LOGIN_TOKEN_INVALID"))
                .andExpect(jsonPath("$.message").value("The browser login token is invalid."))
                .andReturn();
        assertThat(result.getResponse().getContentAsString())
                .doesNotContain(rejectedToken, "upstream-jwt-detail");
        assertThat(consumedAt(login.state())).isNotNull();

        mockMvc.perform(callback(login.state()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BROWSER_LOGIN_STATE_INVALID"));
    }

    @Test
    void malformedTokenEndpointPayloadReturnsStableFailureAndConsumesState() throws Exception {
        StartedLogin login = startLogin();
        TOKEN_BEHAVIOR.set(new TokenResponse(
                200, MediaType.APPLICATION_JSON_VALUE, "{\"token_type\":\"Bearer\"}"));

        MvcResult result = mockMvc.perform(callback(login.state()))
                .andExpect(status().isBadRequest())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.code").value("BROWSER_LOGIN_FAILED"))
                .andExpect(jsonPath("$.message").value("Browser login could not be completed."))
                .andReturn();
        assertThat(result.getResponse().getContentAsString()).doesNotContain("access_token");
        assertThat(consumedAt(login.state())).isNotNull();
    }

    @Test
    void accessTokenWithoutExpiryIsRejected() throws Exception {
        StartedLogin login = startLogin();
        TOKEN_BEHAVIOR.set(successToken(ACCESS_TOKEN));
        when(jwtDecoder.decode(ACCESS_TOKEN)).thenReturn(Jwt.withTokenValue(ACCESS_TOKEN)
                .header("alg", "RS256")
                .issuer(issuerUri())
                .subject("browser-no-expiry-" + UUID.randomUUID())
                .build());

        mockMvc.perform(callback(login.state()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BROWSER_LOGIN_TOKEN_INVALID"))
                .andExpect(jsonPath("$.message").value("The browser login token is invalid."));
    }

    @Test
    void sensitiveLoginValuesAreNotWrittenToLogs(CapturedOutput output) throws Exception {
        StartedLogin successful = startLogin();
        String successfulVerifier = codeVerifier(successful.state());
        when(jwtDecoder.decode(ACCESS_TOKEN)).thenReturn(
                jwt(ACCESS_TOKEN, "browser-log-" + UUID.randomUUID(), Instant.now().plusSeconds(600)));
        mockMvc.perform(callback(successful.state())).andExpect(status().isOk());

        StartedLogin failing = startLogin();
        String failingVerifier = codeVerifier(failing.state());
        TOKEN_BEHAVIOR.set(new TokenResponse(
                400, MediaType.APPLICATION_JSON_VALUE, "{\"error\":\"invalid_grant\"}"));
        mockMvc.perform(callback(failing.state())).andExpect(status().isBadRequest());

        assertThat(output.getAll())
                .doesNotContain(successfulVerifier, failingVerifier, CLIENT_SECRET, ACCESS_TOKEN)
                .doesNotContain(AUTHORIZATION_CODE, successful.state(), failing.state());
    }

    @Test
    void onlyBrowserAuthPathsArePublic() throws Exception {
        mockMvc.perform(get("/api/v1/identity/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(get("/api/v1/projects"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(get("/api/v1/auth/browser/callback/extra"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/browser/authorization-requests/extra"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/auth/browser/other"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/auth/browser/authorization-requests"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/browser/callback"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/auth/browser/callback")
                        .queryParam("code", AUTHORIZATION_CODE)
                        .queryParam("state", "unknown-state"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BROWSER_LOGIN_STATE_INVALID"));
        mockMvc.perform(post("/api/v1/auth/browser/authorization-requests"))
                .andExpect(status().isOk());
    }

    @Test
    void browserLoginConfigurationDefaultsToDisabled() {
        BrowserLoginProperties properties = new BrowserLoginProperties();

        assertThat(properties.isEnabled()).isFalse();
        assertThat(properties.getScopes()).containsExactly("openid", "profile", "email");
        assertThat(properties.getStateTtlSeconds()).isEqualTo(300);
        assertThat(properties.getStateCleanupIntervalMs()).isEqualTo(60000);
    }

    private StartedLogin startLogin() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/browser/authorization-requests"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andReturn();
        String responseBody = result.getResponse().getContentAsString();
        String authorizationUrl = JsonPath.read(responseBody, "$.authorizationUrl");
        String expiresAt = JsonPath.read(responseBody, "$.expiresAt");
        Map<String, String> parameters = queryParameters(authorizationUrl);
        return new StartedLogin(responseBody, authorizationUrl, parameters, parameters.get("state"), expiresAt);
    }

    private static RequestBuilder callback(String state) {
        return get("/api/v1/auth/browser/callback")
                .queryParam("code", AUTHORIZATION_CODE)
                .queryParam("state", state);
    }

    private String codeVerifier(String state) {
        return jdbcTemplate.queryForObject(
                "select code_verifier from rh_browser_login_state where state = ?", String.class, state);
    }

    private String redirectUri(String state) {
        return jdbcTemplate.queryForObject(
                "select redirect_uri from rh_browser_login_state where state = ?", String.class, state);
    }

    private Instant stateExpiresAt(String state) {
        Timestamp value = jdbcTemplate.queryForObject(
                "select expires_at from rh_browser_login_state where state = ?", Timestamp.class, state);
        return value.toInstant();
    }

    private Instant consumedAt(String state) {
        Timestamp value = jdbcTemplate.queryForObject(
                "select consumed_at from rh_browser_login_state where state = ?", Timestamp.class, state);
        return value == null ? null : value.toInstant();
    }

    private static Jwt jwt(String tokenValue, String subject, Instant expiresAt) {
        return Jwt.withTokenValue(tokenValue)
                .header("alg", "RS256")
                .issuer(issuerUri())
                .subject(subject)
                .claim("preferred_username", subject)
                .issuedAt(expiresAt.minusSeconds(300))
                .expiresAt(expiresAt)
                .build();
    }

    private static Map<String, String> queryParameters(String url) {
        int queryStart = url.indexOf('?');
        assertThat(queryStart).as("authorization URL query").isPositive();
        return parseForm(url.substring(queryStart + 1));
    }

    private static Map<String, String> parseForm(String encoded) {
        Map<String, String> parameters = new LinkedHashMap<>();
        for (String pair : encoded.split("&")) {
            int separator = pair.indexOf('=');
            String key = URLDecoder.decode(
                    separator >= 0 ? pair.substring(0, separator) : pair, StandardCharsets.UTF_8);
            String value = separator >= 0
                    ? URLDecoder.decode(pair.substring(separator + 1), StandardCharsets.UTF_8)
                    : "";
            parameters.put(key, value);
        }
        return parameters;
    }

    private static String s256(String codeVerifier) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(codeVerifier.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private static String issuerUri() {
        return "http://127.0.0.1:" + IDENTITY_SERVER.getAddress().getPort();
    }

    private static HttpServer startIdentityServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/.well-known/openid-configuration", exchange -> {
                DISCOVERY_REQUESTS.incrementAndGet();
                String issuer = issuerUri();
                String body = DISCOVERY_RESPONSE.get();
                if (body == null) {
                    body = discoveryDocument(
                            issuer, issuer + "/oauth2/authorize", issuer + "/oauth2/token");
                }
                respond(exchange, 200, MediaType.APPLICATION_JSON_VALUE, body);
            });
            server.createContext("/oauth2/token", exchange -> {
                TOKEN_REQUESTS.incrementAndGet();
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                LAST_TOKEN_REQUEST.set(new RecordedTokenRequest(
                        exchange.getRequestMethod(),
                        exchange.getRequestHeaders().getFirst("Content-Type"),
                        body));
                TokenResponse response = TOKEN_BEHAVIOR.get();
                respond(exchange, response.status(), response.contentType(), response.body());
            });
            server.start();
            return server;
        } catch (IOException exception) {
            throw new IllegalStateException("Could not start local identity server", exception);
        }
    }

    private static void respond(HttpExchange exchange, int status, String contentType, String body)
            throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    private static TokenResponse successToken(String accessToken) {
        return new TokenResponse(
                200,
                MediaType.APPLICATION_JSON_VALUE,
                "{\"access_token\":\"" + accessToken
                        + "\",\"token_type\":\"Bearer\",\"expires_in\":300}");
    }

    private static String discoveryDocument(
            String issuer, String authorizationEndpoint, String tokenEndpoint) {
        return "{\"issuer\":\"" + issuer + "\","
                + "\"authorization_endpoint\":\"" + authorizationEndpoint + "\","
                + "\"token_endpoint\":\"" + tokenEndpoint + "\","
                + "\"jwks_uri\":\"" + issuer + "/oauth2/jwks\","
                + "\"response_types_supported\":[\"code\"],"
                + "\"subject_types_supported\":[\"public\"],"
                + "\"id_token_signing_alg_values_supported\":[\"RS256\"],"
                + "\"token_endpoint_auth_methods_supported\":[\"client_secret_post\",\"client_secret_basic\",\"none\"],"
                + "\"scopes_supported\":[\"openid\",\"profile\",\"email\"]}";
    }

    private record StartedLogin(
            String responseBody, String authorizationUrl, Map<String, String> parameters, String state,
            String expiresAtText) {
    }

    private record TokenResponse(int status, String contentType, String body) {
    }

    private record RecordedTokenRequest(String method, String contentType, String body) {
        Map<String, String> formParameters() {
            return parseForm(body);
        }
    }
}

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BrowserOidcLoginDisabledIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationContext applicationContext;

    @Test
    void browserLoginEndpointsRequireExplicitEnablement() throws Exception {
        mockMvc.perform(post("/api/v1/auth/browser/authorization-requests"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/auth/browser/callback")
                        .queryParam("code", "authorization-code")
                        .queryParam("state", "unknown-state"))
                .andExpect(status().isUnauthorized());
        assertThat(applicationContext.getBeansOfType(BrowserLoginService.class)).isEmpty();
        assertThat(applicationContext.getBeansOfType(BrowserAuthController.class)).isEmpty();
    }
}
