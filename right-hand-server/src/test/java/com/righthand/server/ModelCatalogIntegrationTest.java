package com.righthand.server;

import static com.righthand.server.TestJwt.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.identity.security.BrainIdJwtAuthenticationConverter;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ModelCatalogIntegrationTest {
    private static final String READ = "model:read";
    private static final String MANAGE = "model:manage";
    private static final String CATALOG = "/api/v1/model-catalog";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private BrainIdJwtAuthenticationConverter authenticationConverter;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void modelReadPermissionIsSeededForUserAndAdminRoles() {
        Map<String, Object> permission = jdbcTemplate.queryForMap(
                "select id from rh_identity_permission where code = 'model:read'");
        assertThat(((Number) permission.get("id")).longValue()).isEqualTo(14L);
        List<String> roleCodes = jdbcTemplate.queryForList(
                "select r.code from rh_identity_role r "
                        + "join rh_identity_role_permission rp on rp.role_id = r.id "
                        + "join rh_identity_permission p on p.id = rp.permission_id "
                        + "where p.code = 'model:read' order by r.code",
                String.class);
        assertThat(roleCodes).containsExactly("ADMIN", "USER");
    }

    @Test
    void seededRolesGrantCatalogReadAndKeepAdminManagementSeparate() throws Exception {
        AbstractAuthenticationToken userToken = authenticationConverter.convert(
                tokenFor("model-catalog-user-" + uniqueSuffix()));
        assertThat(authorityNames(userToken)).contains(READ).doesNotContain(MANAGE);
        mockMvc.perform(get(CATALOG).with(authentication(userToken)))
                .andExpect(status().isOk());
        expectForbidden(get("/api/v1/models").with(authentication(userToken)));

        AbstractAuthenticationToken adminToken = authenticationConverter.convert(tokenFor("admin-subject"));
        assertThat(authorityNames(adminToken)).contains(READ, MANAGE);
        mockMvc.perform(get(CATALOG).with(authentication(adminToken)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/models").with(authentication(adminToken)))
                .andExpect(status().isOk());
    }

    @Test
    void modelCatalogRequiresAuthenticationAndModelReadAuthority() throws Exception {
        mockMvc.perform(get(CATALOG))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());

        expectForbidden(get(CATALOG).with(auth("model-catalog-nobody-" + uniqueSuffix())));
        expectForbidden(get(CATALOG).with(auth("model-catalog-manager-" + uniqueSuffix(), MANAGE)));

        JwtRequestPostProcessor reader = reader();
        mockMvc.perform(get(CATALOG).with(reader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.data").doesNotExist());
        expectForbidden(get("/api/v1/models").with(reader));
        expectForbidden(get("/api/v1/model-providers").with(reader));
    }

    @Test
    void modelCatalogReturnsOnlyEnabledModelsFromEnabledProviders() throws Exception {
        String capability = uniqueCapability();
        long enabledProviderId = createProvider(true);
        long disabledProviderId = createProvider(false);
        String visibleCode = "model-visible-" + uniqueSuffix();
        String disabledModelCode = "model-disabled-" + uniqueSuffix();
        String disabledProviderModelCode = "model-hidden-" + uniqueSuffix();
        String otherCapabilityCode = "model-other-" + uniqueSuffix();
        createModel(enabledProviderId, visibleCode, capability, true);
        createModel(enabledProviderId, disabledModelCode, capability, false);
        createModel(disabledProviderId, disabledProviderModelCode, capability, true);
        createModel(enabledProviderId, otherCapabilityCode, uniqueCapability(), true);

        MvcResult result = mockMvc.perform(get(CATALOG)
                        .param("capability", capability)
                        .param("page", "0")
                        .param("size", "20")
                        .with(reader()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].modelCode").value(visibleCode))
                .andReturn();
        List<String> codes = JsonPath.read(result.getResponse().getContentAsString(), "$.items[*].modelCode");
        assertThat(codes).containsExactly(visibleCode);
    }

    @Test
    void modelCatalogFiltersByExactCapabilityAndReturnsEmptyPageWhenNoModelMatches() throws Exception {
        String capability = uniqueCapability();
        String otherCapability = uniqueCapability();
        long providerId = createProvider(true);
        String firstCode = "model-" + uniqueSuffix();
        String secondCode = "model-" + uniqueSuffix();
        String otherCode = "model-" + uniqueSuffix();
        createModel(providerId, firstCode, capability, true);
        createModel(providerId, secondCode, capability, true);
        createModel(providerId, otherCode, otherCapability, true);

        MvcResult filtered = mockMvc.perform(get(CATALOG)
                        .param("capability", capability)
                        .param("page", "0")
                        .param("size", "20")
                        .with(reader()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andReturn();
        List<String> codes = JsonPath.read(filtered.getResponse().getContentAsString(), "$.items[*].modelCode");
        assertThat(codes).containsExactly(firstCode, secondCode);

        mockMvc.perform(get(CATALOG)
                        .param("capability", "  " + capability + "  ")
                        .with(reader()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));

        mockMvc.perform(get(CATALOG)
                        .param("capability", "unknown-" + uniqueSuffix())
                        .with(reader()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void modelCatalogPaginatesInStableIdOrder() throws Exception {
        String capability = uniqueCapability();
        long providerId = createProvider(true);
        String firstCode = "model-" + uniqueSuffix();
        String secondCode = "model-" + uniqueSuffix();
        String thirdCode = "model-" + uniqueSuffix();
        createModel(providerId, firstCode, capability, true);
        createModel(providerId, secondCode, capability, true);
        createModel(providerId, thirdCode, capability, true);

        MvcResult firstPage = mockMvc.perform(get(CATALOG)
                        .param("capability", capability)
                        .param("page", "0")
                        .param("size", "2")
                        .with(reader()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andReturn();
        List<String> firstPageCodes = JsonPath.read(
                firstPage.getResponse().getContentAsString(), "$.items[*].modelCode");
        assertThat(firstPageCodes).containsExactly(firstCode, secondCode);

        MvcResult secondPage = mockMvc.perform(get(CATALOG)
                        .param("capability", capability)
                        .param("page", "1")
                        .param("size", "2")
                        .with(reader()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andReturn();
        List<String> secondPageCodes = JsonPath.read(
                secondPage.getResponse().getContentAsString(), "$.items[*].modelCode");
        assertThat(secondPageCodes).containsExactly(thirdCode);

        MvcResult repeated = mockMvc.perform(get(CATALOG)
                        .param("capability", capability)
                        .param("page", "0")
                        .param("size", "2")
                        .with(reader()))
                .andExpect(status().isOk())
                .andReturn();
        List<String> repeatedCodes = JsonPath.read(
                repeated.getResponse().getContentAsString(), "$.items[*].modelCode");
        assertThat(repeatedCodes).containsExactly(firstCode, secondCode);
    }

    @Test
    void modelCatalogResponseExposesOnlyPublicModelFields() throws Exception {
        String capability = uniqueCapability();
        String suffix = uniqueSuffix();
        String providerCode = "provider-" + suffix;
        String baseUrl = "https://sensitive-" + suffix + ".example.test/v1";
        String apiKeyEnv = "SECRET_" + suffix.toUpperCase() + "_KEY";
        long providerId = createProvider(providerCode, "openai", baseUrl, apiKeyEnv, true);
        String modelCode = "model-" + suffix;
        String modelDisplayName = "Model " + suffix;
        createModel(providerId, modelCode, modelDisplayName, capability, "12.5000", true);

        MvcResult result = mockMvc.perform(get(CATALOG)
                        .param("capability", capability)
                        .with(reader()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].modelCode").value(modelCode))
                .andExpect(jsonPath("$.items[0].displayName").value(modelDisplayName))
                .andExpect(jsonPath("$.items[0].capability").value(capability))
                .andExpect(jsonPath("$.items[0].providerCode").value(providerCode))
                .andExpect(jsonPath("$.items[0].providerDisplayName").value("Provider " + providerCode))
                .andExpect(jsonPath("$.items[0].protocol").value("openai"))
                .andExpect(jsonPath("$.items[0].apiKeyEnv").doesNotExist())
                .andExpect(jsonPath("$.items[0].baseUrl").doesNotExist())
                .andExpect(jsonPath("$.items[0].apiKey").doesNotExist())
                .andExpect(jsonPath("$.items[0].providerId").doesNotExist())
                .andExpect(jsonPath("$.items[0].id").doesNotExist())
                .andExpect(jsonPath("$.items[0].enabled").doesNotExist())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        assertThat(new BigDecimal(JsonPath.read(body, "$.items[0].unitCost").toString()))
                .isEqualByComparingTo("12.5000");
        Map<String, Object> item = JsonPath.read(body, "$.items[0]");
        assertThat(item.keySet()).containsExactlyInAnyOrder(
                "modelCode", "displayName", "capability", "unitCost",
                "providerCode", "providerDisplayName", "protocol");
        assertThat(body).doesNotContain(baseUrl).doesNotContain(apiKeyEnv);
    }

    @Test
    void invalidPageParametersAreRejected() throws Exception {
        JwtRequestPostProcessor reader = reader();
        mockMvc.perform(get(CATALOG)
                        .param("page", "-1")
                        .param("size", "20")
                        .with(reader))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
        mockMvc.perform(get(CATALOG)
                        .param("page", "0")
                        .param("size", "0")
                        .with(reader))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
        mockMvc.perform(get(CATALOG)
                        .param("page", "0")
                        .param("size", "101")
                        .with(reader))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
    }

    @Test
    void adminModelEndpointsStillRequireModelManageAuthority() throws Exception {
        String suffix = uniqueSuffix();
        String capability = uniqueCapability();
        JwtRequestPostProcessor manager = auth("model-catalog-admin-" + suffix, MANAGE);
        Map<String, Object> providerBody = new LinkedHashMap<>();
        providerBody.put("code", "provider-" + suffix);
        providerBody.put("displayName", "Admin provider");
        providerBody.put("protocol", "openai");
        providerBody.put("baseUrl", "https://admin.example.test/v1");
        providerBody.put("apiKeyEnv", "ADMIN_PROVIDER_KEY");
        providerBody.put("enabled", true);
        MvcResult provider = mockMvc.perform(post("/api/v1/model-providers")
                        .with(manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(providerBody)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.apiKeyEnv").value("ADMIN_PROVIDER_KEY"))
                .andReturn();
        long providerId = readLong(provider.getResponse().getContentAsString(), "$.id");

        Map<String, Object> modelBody = new LinkedHashMap<>();
        modelBody.put("providerId", providerId);
        modelBody.put("modelCode", "model-" + suffix);
        modelBody.put("displayName", "Admin model");
        modelBody.put("capability", capability);
        modelBody.put("unitCost", new BigDecimal("3.0000"));
        modelBody.put("enabled", true);
        mockMvc.perform(post("/api/v1/models")
                        .with(manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(modelBody)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.modelCode").value("model-" + suffix));
        mockMvc.perform(get("/api/v1/models")
                        .param("capability", capability)
                        .with(manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
        expectForbidden(get(CATALOG).with(manager));

        JwtRequestPostProcessor reader = reader();
        expectForbidden(get("/api/v1/models").with(reader));
        expectForbidden(post("/api/v1/models")
                .with(reader)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(modelBody)));
    }

    private long createProvider(boolean enabled) throws Exception {
        String code = "provider-" + uniqueSuffix();
        return createProvider(code, "openai", "https://provider.example.test", "PROVIDER_API_KEY", enabled);
    }

    private long createProvider(
            String code, String protocol, String baseUrl, String apiKeyEnv, boolean enabled) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code);
        body.put("displayName", "Provider " + code);
        body.put("protocol", protocol);
        body.put("baseUrl", baseUrl);
        body.put("apiKeyEnv", apiKeyEnv);
        body.put("enabled", enabled);
        MvcResult result = mockMvc.perform(post("/api/v1/model-providers")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return readLong(result.getResponse().getContentAsString(), "$.id");
    }

    private long createModel(long providerId, String modelCode, String capability, boolean enabled) throws Exception {
        return createModel(providerId, modelCode, "Model " + modelCode, capability, "8.0000", enabled);
    }

    private long createModel(
            long providerId,
            String modelCode,
            String displayName,
            String capability,
            String unitCost,
            boolean enabled) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("providerId", providerId);
        body.put("modelCode", modelCode);
        body.put("displayName", displayName);
        body.put("capability", capability);
        body.put("unitCost", new BigDecimal(unitCost));
        body.put("enabled", enabled);
        MvcResult result = mockMvc.perform(post("/api/v1/models")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return readLong(result.getResponse().getContentAsString(), "$.id");
    }

    private void expectForbidden(MockHttpServletRequestBuilder request) throws Exception {
        mockMvc.perform(request)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    private static JwtRequestPostProcessor reader() {
        return auth("model-catalog-reader-" + uniqueSuffix(), READ);
    }

    private static JwtRequestPostProcessor manager() {
        return auth("model-catalog-manager-" + uniqueSuffix(), MANAGE);
    }

    private static String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private static String uniqueCapability() {
        return "CAT" + uniqueSuffix().substring(0, 16);
    }

    private static long readLong(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }

    private static Jwt tokenFor(String subject) {
        return Jwt.withTokenValue("model-catalog-test-token")
                .header("alg", "none")
                .issuer(TestJwt.ISSUER)
                .subject(subject)
                .claim("preferred_username", subject)
                .build();
    }

    private static List<String> authorityNames(AbstractAuthenticationToken token) {
        return token.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();
    }
}
