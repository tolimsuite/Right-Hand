package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.identity.service.IdentityService;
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
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SkillCatalogIntegrationTest {
    private static final String READ = "skill:read";
    private static final String MANAGE = "skill:manage";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private IdentityService identityService;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void skillPermissionsAreSeededForUserAndMgtRoles() {
        Map<String, Object> read = jdbcTemplate.queryForMap(
                "select id from rh_identity_permission where code = 'skill:read'");
        Map<String, Object> manage = jdbcTemplate.queryForMap(
                "select id from rh_identity_permission where code = 'skill:manage'");
        assertThat(((Number) read.get("id")).longValue()).isEqualTo(12L);
        assertThat(((Number) manage.get("id")).longValue()).isEqualTo(13L);
        assertThat(permissionIdsForRole(1L)).contains(12L);
        assertThat(permissionIdsForRole(2L)).contains(12L, 13L);
    }

    @Test
    void seededRolesGrantCatalogReadToUsersAndManageToMgts() throws Exception {
        OAuth2AuthenticationToken userToken = TestAuth.fromPrincipal(identityService.resolvePrincipal(
                TestAuth.idToken("skill-role-user-" + uniqueSuffix(), "user")));
        assertThat(authorityNames(userToken)).contains("skill:read").doesNotContain("skill:manage");
        mockMvc.perform(get(API_PATH + "/skills").with(TestAuth.authenticated(userToken)))
                .andExpect(status().isOk());
        mockMvc.perform(post(API_PATH + "/skills")
                        .with(TestAuth.authenticated(userToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(skillBody("skill-" + uniqueSuffix(), "Denied skill", "Denied")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        OAuth2AuthenticationToken mgtToken = TestAuth.fromPrincipal(
                identityService.resolvePrincipal(TestAuth.idToken("mgt-subject", "user")));
        assertThat(authorityNames(mgtToken)).contains("skill:read", "skill:manage");
        mockMvc.perform(post(API_PATH + "/skills")
                        .with(TestAuth.authenticated(mgtToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(skillBody("skill-" + uniqueSuffix(), "Mgt skill", "Created by MGT")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));
    }

    @Test
    void catalogEndpointsRequireSkillAuthorities() throws Exception {
        mockMvc.perform(get(API_PATH + "/skills"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        RequestPostProcessor nobody = auth("skill-nobody-" + uniqueSuffix());
        expectForbidden(get(API_PATH + "/skills").with(nobody));
        expectForbidden(get(API_PATH + "/skills/1").with(nobody));
        expectForbidden(post(API_PATH + "/skills")
                .with(nobody)
                .contentType(MediaType.APPLICATION_JSON)
                .content(skillBody("skill-" + uniqueSuffix(), "Denied skill", null)));
        expectForbidden(post(API_PATH + "/skills/1/versions")
                .with(nobody)
                .contentType(MediaType.APPLICATION_JSON)
                .content(versionBody("1.0.0", "{}", uniqueDigest())));

        RequestPostProcessor reader = auth("skill-reader-" + uniqueSuffix(), READ);
        mockMvc.perform(get(API_PATH + "/skills").with(reader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray());
        expectForbidden(post(API_PATH + "/skills")
                .with(reader)
                .contentType(MediaType.APPLICATION_JSON)
                .content(skillBody("skill-" + uniqueSuffix(), "Denied skill", null)));
        expectForbidden(post(API_PATH + "/skills/1/versions")
                .with(reader)
                .contentType(MediaType.APPLICATION_JSON)
                .content(versionBody("1.0.0", "{}", uniqueDigest())));

        RequestPostProcessor manager = auth("skill-manager-" + uniqueSuffix(), MANAGE);
        long skillId = createSkill(manager, "skill-" + uniqueSuffix(), "Managed skill", "Managed");
        expectForbidden(get(API_PATH + "/skills").with(manager));
        expectForbidden(get(API_PATH + "/skills/" + skillId).with(manager));
        mockMvc.perform(post(API_PATH + "/skills/{skillId}/versions", skillId)
                        .with(manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(versionBody("1.0.0", "{}", uniqueDigest())))
                .andExpect(status().isCreated());
    }

    @Test
    void createSkillReturnsCreatedRepresentationAndLocation() throws Exception {
        TestActor actor = createActor("skill-creator", MANAGE);
        String code = "skill-" + uniqueSuffix();

        MvcResult created = mockMvc.perform(post(API_PATH + "/skills")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(skillBody("  " + code + "  ", "  Skill Name  ", "Skill description")))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.name").value("Skill Name"))
                .andExpect(jsonPath("$.description").value("Skill description"))
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.ownerUserId").value((int) actor.userId()))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andExpect(jsonPath("$.versions").isArray())
                .andExpect(jsonPath("$.versions.length()").value(0))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andReturn();
        String createdBody = created.getResponse().getContentAsString();
        long skillId = readLong(createdBody, "$.id");
        assertThat(created.getResponse().getHeader("Location"))
                .endsWith(API_PATH + "/skills/" + skillId);

        TestActor reader = createActor("skill-detail-reader", READ);
        mockMvc.perform(get(API_PATH + "/skills/{skillId}", skillId).with(reader.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) skillId))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.name").value("Skill Name"))
                .andExpect(jsonPath("$.description").value("Skill description"))
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.ownerUserId").value((int) actor.userId()))
                .andExpect(jsonPath("$.versions.length()").value(0))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void duplicateSkillCodeReturnsConflict() throws Exception {
        TestActor manager = createActor("skill-duplicate-manager", MANAGE);
        String code = "skill-" + uniqueSuffix();
        long firstId = createSkill(manager.caller(), code, "First skill", "First");

        mockMvc.perform(post(API_PATH + "/skills")
                        .with(manager.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(skillBody(" " + code + " ", "Duplicate skill", "Duplicate")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SKILL_CODE_CONFLICT"))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors").isArray());

        TestActor reader = createActor("skill-duplicate-reader", READ);
        mockMvc.perform(get(API_PATH + "/skills/{skillId}", firstId).with(reader.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("First skill"));
    }

    @Test
    void listSkillsReturnsPagedSummaries() throws Exception {
        RequestPostProcessor manager = auth("skill-list-manager-" + uniqueSuffix(), MANAGE);
        TestActor reader = createActor("skill-list-reader", READ);
        String firstCode = "skill-" + uniqueSuffix();
        String secondCode = "skill-" + uniqueSuffix();
        String thirdCode = "skill-" + uniqueSuffix();
        createSkill(manager, firstCode, "First", "One");
        createSkill(manager, secondCode, "Second", "Two");
        createSkill(manager, thirdCode, "Third", "Three");

        MvcResult result = mockMvc.perform(get(API_PATH + "/skills")
                        .param("page", "0")
                        .param("size", "100")
                        .with(reader.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(100))
                .andExpect(jsonPath("$.total").isNumber())
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.items[0].versions").doesNotExist())
                .andExpect(jsonPath("$.data").doesNotExist())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        List<String> codes = JsonPath.read(body, "$.items[*].code");
        assertThat(codes).contains(firstCode, secondCode, thirdCode);
        assertThat(readLong(body, "$.total")).isGreaterThanOrEqualTo(3L);

        mockMvc.perform(get(API_PATH + "/skills")
                        .param("page", "1")
                        .param("size", "1")
                        .with(reader.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.total").isNumber());
    }

    @Test
    void invalidPageParametersReturnValidationFailure() throws Exception {
        TestActor reader = createActor("skill-page-reader", READ);
        mockMvc.perform(get(API_PATH + "/skills")
                        .param("page", "-1")
                        .param("size", "20")
                        .with(reader.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE"));
        mockMvc.perform(get(API_PATH + "/skills")
                        .param("page", "0")
                        .param("size", "0")
                        .with(reader.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
        mockMvc.perform(get(API_PATH + "/skills")
                        .param("page", "0")
                        .param("size", "101")
                        .with(reader.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
    }

    @Test
    void getSkillReturnsDetailWithVersions() throws Exception {
        RequestPostProcessor manager = auth("skill-version-detail-manager-" + uniqueSuffix(), MANAGE);
        TestActor reader = createActor("skill-version-detail-reader", READ);
        String code = "skill-" + uniqueSuffix();
        long skillId = createSkill(manager, code, "Detailed skill", "Has versions");
        String manifestOne = "{\"name\":\"skill\",\"inputs\":[\"topic\"]}";
        String manifestTwo = "{\"name\":\"skill\",\"inputs\":[\"topic\",\"style\"]}";
        String digestOne = uniqueDigest();
        String digestTwo = uniqueDigest();
        publishVersion(manager, skillId, "1.0.0", manifestOne, digestOne);
        publishVersion(manager, skillId, "1.1.0", manifestTwo, digestTwo);

        MvcResult result = mockMvc.perform(get(API_PATH + "/skills/{skillId}", skillId).with(reader.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) skillId))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.name").value("Detailed skill"))
                .andExpect(jsonPath("$.description").value("Has versions"))
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.versions.length()").value(2))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        List<String> versions = JsonPath.read(body, "$.versions[*].version");
        assertThat(versions).containsExactlyInAnyOrder("1.0.0", "1.1.0");
        List<String> digests = JsonPath.read(body, "$.versions[*].packageDigest");
        assertThat(digests).containsExactlyInAnyOrder(digestOne, digestTwo);
        List<String> manifests = JsonPath.read(body, "$.versions[*].manifestJson");
        assertThat(manifests).containsExactlyInAnyOrder(manifestOne, manifestTwo);
        List<String> createdAtValues = JsonPath.read(body, "$.versions[*].createdAt");
        assertThat(createdAtValues).hasSize(2).allMatch(value -> value != null && !value.isBlank());
        List<Integer> versionIds = JsonPath.read(body, "$.versions[*].id");
        assertThat(versionIds).hasSize(2).allMatch(id -> id > 0);
    }

    @Test
    void publishVersionReturnsCreatedLocationAndUpdatedDetail() throws Exception {
        RequestPostProcessor manager = auth("skill-publish-manager-" + uniqueSuffix(), MANAGE);
        TestActor reader = createActor("skill-publish-reader", READ);
        long skillId = createSkill(manager, "skill-" + uniqueSuffix(), "Publishable skill", "Publish details");
        String digest = uniqueDigest();
        String manifest = "{\"name\":\"publishable\",\"version\":1}";

        MvcResult published = mockMvc.perform(post(API_PATH + "/skills/{skillId}/versions", skillId)
                        .with(manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(versionBody(" 1.0.0 ", manifest, digest.toUpperCase())))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.id").value((int) skillId))
                .andExpect(jsonPath("$.versions.length()").value(1))
                .andExpect(jsonPath("$.versions[0].version").value("1.0.0"))
                .andExpect(jsonPath("$.versions[0].packageDigest").value(digest))
                .andExpect(jsonPath("$.versions[0].manifestJson").value(manifest))
                .andExpect(jsonPath("$.versions[0].createdAt").isNotEmpty())
                .andReturn();
        assertThat(published.getResponse().getHeader("Location"))
                .endsWith(API_PATH + "/skills/" + skillId);

        mockMvc.perform(get(API_PATH + "/skills/{skillId}", skillId).with(reader.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versions.length()").value(1))
                .andExpect(jsonPath("$.versions[0].version").value("1.0.0"))
                .andExpect(jsonPath("$.versions[0].packageDigest").value(digest))
                .andExpect(jsonPath("$.versions[0].manifestJson").value(manifest));
    }

    @Test
    void duplicateVersionOrDigestReturnsConflict() throws Exception {
        RequestPostProcessor manager = auth("skill-conflict-manager-" + uniqueSuffix(), MANAGE);
        long skillId = createSkill(manager, "skill-" + uniqueSuffix(), "Conflict skill", "Conflicts");
        String digestOne = uniqueDigest();
        String digestTwo = uniqueDigest();
        publishVersion(manager, skillId, "1.0.0", "{\"name\":\"one\"}", digestOne);

        mockMvc.perform(post(API_PATH + "/skills/{skillId}/versions", skillId)
                        .with(manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(versionBody("1.0.0", "{\"name\":\"one\"}", digestTwo)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SKILL_VERSION_CONFLICT"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
        mockMvc.perform(post(API_PATH + "/skills/{skillId}/versions", skillId)
                        .with(manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(versionBody("2.0.0", "{\"name\":\"two\"}", digestOne)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SKILL_PACKAGE_DIGEST_CONFLICT"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());

        publishVersion(manager, skillId, "2.0.0", "{\"name\":\"two\"}", digestTwo);
        mockMvc.perform(get(API_PATH + "/skills/{skillId}", skillId)
                        .with(auth("skill-conflict-reader-" + uniqueSuffix(), READ)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versions.length()").value(2));

        long otherSkillId = createSkill(manager, "skill-" + uniqueSuffix(), "Other skill", "Other");
        publishVersion(manager, otherSkillId, "1.0.0", "{\"name\":\"other\"}", digestOne);
    }

    @Test
    void invalidManifestJsonReturnsValidationFailure() throws Exception {
        RequestPostProcessor manager = auth("skill-manifest-manager-" + uniqueSuffix(), MANAGE);
        long skillId = createSkill(manager, "skill-" + uniqueSuffix(), "Manifest skill", "Manifest checks");
        String[] invalidManifests = {"not-json", "{\"name\":}", "{} trailing"};

        for (int index = 0; index < invalidManifests.length; index++) {
            mockMvc.perform(post(API_PATH + "/skills/{skillId}/versions", skillId)
                            .with(manager)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(versionBody("1.0." + index, invalidManifests[index], uniqueDigest())))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_MANIFEST_JSON"))
                    .andExpect(jsonPath("$.traceId").isNotEmpty())
                    .andExpect(jsonPath("$.fieldErrors").isArray());
        }

        mockMvc.perform(get(API_PATH + "/skills/{skillId}", skillId)
                        .with(auth("skill-manifest-reader-" + uniqueSuffix(), READ)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versions.length()").value(0));
    }

    @Test
    void invalidSkillRequestReturnsValidationFailure() throws Exception {
        RequestPostProcessor manager = auth("skill-validation-manager-" + uniqueSuffix(), MANAGE);
        String invalidBody = skillBody("x".repeat(129), "n".repeat(201), "d".repeat(4001));

        MvcResult result = mockMvc.perform(post(API_PATH + "/skills")
                        .with(manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value("Request validation failed."))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors").isArray())
                .andReturn();
        List<String> fields = JsonPath.read(
                result.getResponse().getContentAsString(), "$.fieldErrors[*].field");
        assertThat(fields).contains("code", "name", "description");

        MvcResult blankResult = mockMvc.perform(post(API_PATH + "/skills")
                        .with(manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\" \",\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andReturn();
        List<String> blankFields = JsonPath.read(
                blankResult.getResponse().getContentAsString(), "$.fieldErrors[*].field");
        assertThat(blankFields).contains("code", "name");
    }

    @Test
    void invalidVersionRequestReturnsValidationFailure() throws Exception {
        RequestPostProcessor manager = auth("skill-version-validation-manager-" + uniqueSuffix(), MANAGE);
        long skillId = createSkill(manager, "skill-" + uniqueSuffix(), "Version validation skill", "Validation");

        MvcResult invalidFormat = mockMvc.perform(post(API_PATH + "/skills/{skillId}/versions", skillId)
                        .with(manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(versionBody(" ", "   ", "not-a-sha256-digest")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors").isArray())
                .andReturn();
        List<String> fields = JsonPath.read(
                invalidFormat.getResponse().getContentAsString(), "$.fieldErrors[*].field");
        assertThat(fields).contains("version", "manifestJson", "packageDigest");

        String oversizedManifest = "{\"data\":\"" + "a".repeat(65536) + "\"}";
        MvcResult tooLong = mockMvc.perform(post(API_PATH + "/skills/{skillId}/versions", skillId)
                        .with(manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(versionBody("v".repeat(65), oversizedManifest, "z".repeat(64))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andReturn();
        List<String> longFields = JsonPath.read(
                tooLong.getResponse().getContentAsString(), "$.fieldErrors[*].field");
        assertThat(longFields).contains("version", "manifestJson", "packageDigest");

        mockMvc.perform(get(API_PATH + "/skills/{skillId}", skillId)
                        .with(auth("skill-version-validation-reader-" + uniqueSuffix(), READ)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versions.length()").value(0));
    }

    @Test
    void missingSkillReturnsNotFound() throws Exception {
        TestActor reader = createActor("skill-missing-reader", READ);
        RequestPostProcessor manager = auth("skill-missing-manager-" + uniqueSuffix(), MANAGE);
        long missingId = 9_000_000_000L;

        mockMvc.perform(get(API_PATH + "/skills/{skillId}", missingId).with(reader.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SKILL_NOT_FOUND"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
        mockMvc.perform(post(API_PATH + "/skills/{skillId}/versions", missingId)
                        .with(manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(versionBody("1.0.0", "{}", uniqueDigest())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SKILL_NOT_FOUND"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    private List<Long> permissionIdsForRole(long roleId) {
        return jdbcTemplate.queryForList(
                "select permission_id from rh_identity_role_permission"
                        + " where role_id = ? and permission_id in (12, 13) order by permission_id",
                Long.class,
                roleId);
    }

    private void expectForbidden(MockHttpServletRequestBuilder request) throws Exception {
        mockMvc.perform(request)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    private long createSkill(
            RequestPostProcessor caller, String code, String name, String description) throws Exception {
        MvcResult result = mockMvc.perform(post(API_PATH + "/skills")
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(skillBody(code, name, description)))
                .andExpect(status().isCreated())
                .andReturn();
        return readLong(result.getResponse().getContentAsString(), "$.id");
    }

    private void publishVersion(
            RequestPostProcessor caller,
            long skillId,
            String version,
            String manifestJson,
            String packageDigest) throws Exception {
        mockMvc.perform(post(API_PATH + "/skills/{skillId}/versions", skillId)
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(versionBody(version, manifestJson, packageDigest)))
                .andExpect(status().isCreated());
    }

    private TestActor createActor(String prefix, String... permissions) throws Exception {
        String subject = prefix + "-" + uniqueSuffix();
        RequestPostProcessor caller = auth(subject, permissions);
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        long userId = readLong(me.getResponse().getContentAsString(), "$.id");
        return new TestActor(subject, userId, caller);
    }

    private String skillBody(String code, String name, String description) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code);
        body.put("name", name);
        body.put("description", description);
        return objectMapper.writeValueAsString(body);
    }

    private String versionBody(String version, String manifestJson, String packageDigest) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("version", version);
        body.put("manifestJson", manifestJson);
        body.put("packageDigest", packageDigest);
        return objectMapper.writeValueAsString(body);
    }

    private static List<String> authorityNames(AbstractAuthenticationToken token) {
        return token.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();
    }

    private static String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private static String uniqueDigest() {
        return uniqueSuffix() + uniqueSuffix();
    }

    private static long readLong(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }

    private record TestActor(String subject, long userId, RequestPostProcessor caller) {
    }
}
