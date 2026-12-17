package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OidcLoginIntegrationTest {
    private static final String OIDC_START = "/oauth2/authorization/brainid";
    private static final String OIDC_CALLBACK = "/login/oauth2/code/brainid";
    private static final String CLIENT_ID = "rh-oidc-client";
    private static final String CLIENT_SECRET = "rh-oidc-client-secret";
    private static final String REDIRECT_URI = "https://app.righthand.test/login/oauth2/code/brainid";
    private static final String AUTHORIZATION_CODE = "browser-authorization-code";
    private static final String OPAQUE_ACCESS_TOKEN = "opaque-access-token-not-a-jwt";
    private static final AtomicInteger DISCOVERY_REQUESTS = new AtomicInteger();
    private static final AtomicInteger TOKEN_REQUESTS = new AtomicInteger();
    private static final AtomicReference<TokenResponse> TOKEN_BEHAVIOR = new AtomicReference<>();
    private static final AtomicReference<RecordedTokenRequest> LAST_TOKEN_REQUEST = new AtomicReference<>();
    private static final RSAKey ID_TOKEN_SIGNING_KEY = generateSigningKey();
    private static final HttpServer IDENTITY_SERVER = startIdentityServer();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void oidcLoginProperties(DynamicPropertyRegistry registry) {
        registry.add("right-hand.identity.issuer-uri", OidcLoginIntegrationTest::issuerUri);
        registry.add("right-hand.identity.browser.client-id", () -> CLIENT_ID);
        registry.add("right-hand.identity.browser.client-secret", () -> CLIENT_SECRET);
        registry.add("right-hand.identity.browser.redirect-uri", () -> REDIRECT_URI);
        registry.add("right-hand.identity.browser.scopes", () -> "openid,profile,email");
    }

    @BeforeEach
    void resetOidcState() {
        DISCOVERY_REQUESTS.set(0);
        TOKEN_REQUESTS.set(0);
        TOKEN_BEHAVIOR.set(null);
        LAST_TOKEN_REQUEST.set(null);
    }

    @AfterAll
    static void stopIdentityServer() {
        IDENTITY_SERVER.stop(0);
    }

    @Test
    void authorizationRequestUsesPkceNonceAndTheConfiguredRedirectUri() throws Exception {
        StartedLogin login = startLogin();

        assertThat(login.authorizationUrl()).startsWith(issuerUri() + "/oauth2/authorize?");
        assertThat(login.parameters())
                .containsEntry("response_type", "code")
                .containsEntry("client_id", CLIENT_ID)
                .containsEntry("redirect_uri", REDIRECT_URI)
                .containsEntry("scope", "openid profile email")
                .containsEntry("code_challenge_method", "S256")
                .containsEntry("state", login.state());
        assertThat(login.parameters().get("nonce")).isNotBlank();
        assertThat(login.parameters().get("code_challenge")).isNotBlank();
        assertThat(login.parameters().get("code_challenge")).isNotEqualTo(login.nonce());
        assertThat(TOKEN_REQUESTS.get()).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from rh_browser_login_state", Integer.class)).isZero();
    }

    @Test
    void callbackExchangesCodeAndCreatesAnOidcSessionWithoutDecodingTheAccessToken() throws Exception {
        StartedLogin login = startLogin();
        String subject = "oidc-user-" + UUID.randomUUID();
        TOKEN_BEHAVIOR.set(successToken(
                OPAQUE_ACCESS_TOKEN, signedIdToken(
                        subject, subject, "admin", login.nonce(), CLIENT_ID, Instant.now().plusSeconds(300))));

        MvcResult callback = mockMvc.perform(get(OIDC_CALLBACK)
                        .session(login.session())
                        .queryParam("code", AUTHORIZATION_CODE)
                        .queryParam("state", login.state()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(API_PATH + "/identity/me"))
                .andReturn();
        MockHttpSession session = (MockHttpSession) callback.getRequest().getSession(false);
        assertThat(session).isNotNull();

        mockMvc.perform(get(API_PATH + "/identity/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subject").value(subject))
                .andExpect(jsonPath("$.userType").value("admin"));
        mockMvc.perform(get(API_PATH + "/mgt/settings").session(session))
                .andExpect(status().isOk());

        RecordedTokenRequest tokenRequest = LAST_TOKEN_REQUEST.get();
        Map<String, String> form = tokenRequest.formParameters();
        assertThat(tokenRequest.method()).isEqualTo("POST");
        assertThat(tokenRequest.contentType()).startsWith(MediaType.APPLICATION_FORM_URLENCODED_VALUE);
        assertThat(form)
                .containsEntry("grant_type", "authorization_code")
                .containsEntry("code", AUTHORIZATION_CODE)
                .containsEntry("redirect_uri", REDIRECT_URI)
                .containsEntry("client_id", CLIENT_ID)
                .containsEntry("client_secret", CLIENT_SECRET);
        assertThat(s256(form.get("code_verifier"))).isEqualTo(login.codeChallenge());
        assertThat(jdbcTemplate.queryForObject(
                "select user_type from rh_identity_user where issuer = ? and subject = ?",
                String.class, issuerUri(), subject)).isEqualTo("admin");
    }

    @Test
    void sessionAuthenticatedMutationRequiresCsrfAndApiRejectsAnonymousRequests() throws Exception {
        MockHttpSession session = loginSession();

        mockMvc.perform(get(API_PATH + "/identity/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").session(session))
                .andExpect(status().isOk())
                .andReturn();
        var xsrfCookie = me.getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrfCookie).isNotNull();
        assertThat(xsrfCookie.isHttpOnly()).isFalse();

        mockMvc.perform(post(API_PATH + "/projects")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"No CSRF\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(API_PATH + "/projects")
                        .session(session)
                        .cookie(xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"OIDC session project\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void bearerTokenCannotAuthenticateARequest() throws Exception {
        mockMvc.perform(get(API_PATH + "/identity/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + OPAQUE_ACCESS_TOKEN))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void callbackRejectsAnIdTokenWithAWrongNonceAndLeavesNoAuthenticatedSession() throws Exception {
        StartedLogin login = startLogin();
        String subject = "oidc-wrong-nonce-" + UUID.randomUUID();
        TOKEN_BEHAVIOR.set(successToken(
                OPAQUE_ACCESS_TOKEN, signedIdToken(
                        subject, subject, "user", login.nonce() + "-wrong", CLIENT_ID,
                        Instant.now().plusSeconds(300))));

        mockMvc.perform(get(OIDC_CALLBACK)
                        .session(login.session())
                        .queryParam("code", AUTHORIZATION_CODE)
                        .queryParam("state", login.state()))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("X-Trace-Id"))
                .andExpect(jsonPath("$.code").value("OIDC_LOGIN_FAILED"))
                .andExpect(jsonPath("$.message").value("OIDC login could not be completed."));

        mockMvc.perform(get(API_PATH + "/identity/me").session(login.session()))
                .andExpect(status().isUnauthorized());
    }

    private MockHttpSession loginSession() throws Exception {
        StartedLogin login = startLogin();
        String subject = "oidc-session-user-" + UUID.randomUUID();
        TOKEN_BEHAVIOR.set(successToken(
                OPAQUE_ACCESS_TOKEN, signedIdToken(
                        subject, subject, "user", login.nonce(), CLIENT_ID,
                        Instant.now().plusSeconds(300))));
        MvcResult callback = mockMvc.perform(get(OIDC_CALLBACK)
                        .session(login.session())
                        .queryParam("code", AUTHORIZATION_CODE)
                        .queryParam("state", login.state()))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        MockHttpSession session = (MockHttpSession) callback.getRequest().getSession(false);
        assertThat(session).isNotNull();
        return session;
    }

    private StartedLogin startLogin() throws Exception {
        MvcResult result = mockMvc.perform(get(OIDC_START))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        String authorizationUrl = result.getResponse().getRedirectedUrl();
        Map<String, String> parameters = queryParameters(authorizationUrl);
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(session).isNotNull();
        return new StartedLogin(
                session, authorizationUrl, parameters, parameters.get("state"),
                parameters.get("nonce"), parameters.get("code_challenge"));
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
                respond(exchange, 200, MediaType.APPLICATION_JSON_VALUE, discoveryDocument());
            });
            server.createContext("/oauth2/jwks", exchange -> respond(
                    exchange, 200, MediaType.APPLICATION_JSON_VALUE,
                    new JWKSet(ID_TOKEN_SIGNING_KEY.toPublicJWK()).toString()));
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

    private static TokenResponse successToken(String accessToken, String idToken) {
        return new TokenResponse(
                200,
                MediaType.APPLICATION_JSON_VALUE,
                "{\"access_token\":\"" + accessToken
                        + "\",\"token_type\":\"Bearer\",\"expires_in\":300,\"id_token\":\""
                        + idToken + "\"}");
    }

    private static String signedIdToken(
            String subject, String username, String userType, String nonce, String audience, Instant expiresAt) {
        try {
            Instant now = Instant.now();
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer(issuerUri())
                    .subject(subject)
                    .audience(audience)
                    .issueTime(Date.from(now))
                    .expirationTime(Date.from(expiresAt))
                    .claim("preferred_username", username)
                    .claim("user_type", userType)
                    .claim("nonce", nonce)
                    .build();
            SignedJWT signedJwt = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.RS256)
                            .keyID(ID_TOKEN_SIGNING_KEY.getKeyID()).build(),
                    claims);
            signedJwt.sign(new RSASSASigner((RSAPrivateKey) ID_TOKEN_SIGNING_KEY.toRSAPrivateKey()));
            return signedJwt.serialize();
        } catch (Exception exception) {
            throw new IllegalStateException("Could not sign the test ID token", exception);
        }
    }

    private static RSAKey generateSigningKey() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair pair = generator.generateKeyPair();
            return new RSAKey.Builder((RSAPublicKey) pair.getPublic())
                    .privateKey((RSAPrivateKey) pair.getPrivate())
                    .keyID("rh-oidc-login-test")
                    .algorithm(JWSAlgorithm.RS256)
                    .build();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Could not create the test signing key", exception);
        }
    }

    private static String discoveryDocument() {
        String issuer = issuerUri();
        return "{\"issuer\":\"" + issuer + "\","
                + "\"authorization_endpoint\":\"" + issuer + "/oauth2/authorize\","
                + "\"token_endpoint\":\"" + issuer + "/oauth2/token\","
                + "\"jwks_uri\":\"" + issuer + "/oauth2/jwks\","
                + "\"response_types_supported\":[\"code\"],"
                + "\"subject_types_supported\":[\"public\"],"
                + "\"id_token_signing_alg_values_supported\":[\"RS256\"],"
                + "\"token_endpoint_auth_methods_supported\":"
                + "[\"client_secret_post\",\"client_secret_basic\",\"none\"],"
                + "\"scopes_supported\":[\"openid\",\"profile\",\"email\"]}";
    }

    private record StartedLogin(
            MockHttpSession session,
            String authorizationUrl,
            Map<String, String> parameters,
            String state,
            String nonce,
            String codeChallenge) {
    }

    private record TokenResponse(int status, String contentType, String body) {
    }

    private record RecordedTokenRequest(String method, String contentType, String body) {
        Map<String, String> formParameters() {
            return parseForm(body);
        }
    }
}
