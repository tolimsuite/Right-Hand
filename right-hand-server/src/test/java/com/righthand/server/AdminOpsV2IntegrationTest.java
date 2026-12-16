package com.righthand.server;

import static com.righthand.server.TestJwt.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminOpsV2IntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void adminManagePermissionIsSeededForAdministratorsOnly() {
        Long permissionId = jdbcTemplate.queryForObject(
                "select id from rh_identity_permission where code = 'admin:manage'", Long.class);
        assertThat(permissionId).isEqualTo(120L);

        List<Long> userRolePermission = jdbcTemplate.queryForList(
                "select permission_id from rh_identity_role_permission where role_id = 1 and permission_id = 120",
                Long.class);
        List<Long> adminRolePermission = jdbcTemplate.queryForList(
                "select permission_id from rh_identity_role_permission where role_id = 2 and permission_id = 120",
                Long.class);
        assertThat(userRolePermission).isEmpty();
        assertThat(adminRolePermission).containsExactly(120L);
    }

    @Test
    void adminEndpointsRequireAdminManage() throws Exception {
        mockMvc.perform(get("/api/v1/admin/settings"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(get("/api/v1/admin/settings").with(auth("no-admin-permission-" + suffix(), "studio:read")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get("/api/v1/admin/settings").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray());
    }

    @Test
    void settingsAndDictionariesCanBeManaged() throws Exception {
        JwtRequestPostProcessor admin = admin();
        String key = "site.name." + suffix();
        mockMvc.perform(put("/api/v1/admin/settings/{key}", key)
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\":\"Right-Hand\",\"description\":\"Site name\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.key").value(key))
                .andExpect(jsonPath("$.value").value("Right-Hand"));

        mockMvc.perform(get("/api/v1/admin/settings/{key}", key).with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value").value("Right-Hand"));
        mockMvc.perform(get("/api/v1/admin/settings").param("keyword", key).with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].key").value(key));
        mockMvc.perform(delete("/api/v1/admin/settings/{key}", key).with(admin))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/admin/settings/{key}", key).with(admin))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ADMIN_SETTING_NOT_FOUND"));

        String code = "kind_" + suffix();
        MvcResult typeCreated = mockMvc.perform(post("/api/v1/admin/dictionaries")
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\",\"name\":\"Kinds\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andReturn();
        long typeId = readLong(typeCreated, "$.id");
        mockMvc.perform(post("/api/v1/admin/dictionaries").with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\",\"name\":\"Kinds\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ADMIN_DICT_TYPE_EXISTS"));

        MvcResult entryCreated = mockMvc.perform(post("/api/v1/admin/dictionaries/{typeId}/entries", typeId)
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"Drama\",\"value\":\"drama\",\"sortOrder\":1,\"enabled\":true}"))
                .andExpect(status().isCreated())
                .andReturn();
        long entryId = readLong(entryCreated, "$.id");
        mockMvc.perform(get("/api/v1/admin/dictionaries/{typeId}/entries", typeId).with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].value").value("drama"));
        mockMvc.perform(put("/api/v1/admin/dictionary-entries/{entryId}", entryId)
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"Drama 2\",\"value\":\"drama2\",\"sortOrder\":2,\"enabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value").value("drama2"));
        mockMvc.perform(delete("/api/v1/admin/dictionary-entries/{entryId}", entryId).with(admin))
                .andExpect(status().isNoContent());
        mockMvc.perform(put("/api/v1/admin/dictionaries/{typeId}", typeId)
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Kinds renamed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Kinds renamed"));
        mockMvc.perform(delete("/api/v1/admin/dictionaries/{typeId}", typeId).with(admin))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/admin/dictionaries/{typeId}", typeId).with(admin))
                .andExpect(status().isNotFound());
    }

    @Test
    void adminContentCanBeManagedAndReadByAuthenticatedUsers() throws Exception {
        JwtRequestPostProcessor admin = admin();
        String suffix = suffix();
        String bannerTitle = "Banner " + suffix;
        MvcResult bannerCreated = mockMvc.perform(post("/api/v1/admin/banners")
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + bannerTitle + "\",\"imageUrl\":\"https://example.test/b.png\",\"enabled\":true,\"sortOrder\":0}"))
                .andExpect(status().isCreated())
                .andReturn();
        long bannerId = readLong(bannerCreated, "$.id");
        mockMvc.perform(put("/api/v1/admin/banners/{id}", bannerId).with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + bannerTitle + "\",\"imageUrl\":\"https://example.test/b2.png\",\"enabled\":true,\"sortOrder\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").value("https://example.test/b2.png"));

        String faqQuestion = "FAQ " + suffix;
        MvcResult faqCreated = mockMvc.perform(post("/api/v1/admin/faqs").with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"" + faqQuestion + "\",\"answer\":\"Answer\",\"enabled\":true,\"sortOrder\":0}"))
                .andExpect(status().isCreated()).andReturn();
        readLong(faqCreated, "$.id");

        MvcResult promptCreated = mockMvc.perform(post("/api/v1/admin/prompts").with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Prompt " + suffix + "\",\"content\":\"Write a story\",\"enabled\":true}"))
                .andExpect(status().isCreated()).andReturn();
        readLong(promptCreated, "$.id");

        mockMvc.perform(post("/api/v1/admin/onboarding-tours").with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"tour_" + suffix + "\",\"title\":\"Welcome\",\"stepsJson\":\"[]\",\"enabled\":true,\"sortOrder\":0}"))
                .andExpect(status().isCreated());
        String seoPath = "seo-" + suffix;
        mockMvc.perform(post("/api/v1/admin/seo-pages").with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"path\":\"" + seoPath + "\",\"title\":\"SEO " + suffix + "\",\"enabled\":true}"))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"));

        JwtRequestPostProcessor reader = auth("content-reader-" + suffix);
        mockMvc.perform(get("/api/v1/content/banners").with(reader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.title == '" + bannerTitle + "')].imageUrl").value("https://example.test/b2.png"));
        mockMvc.perform(get("/api/v1/content/faqs").with(reader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.question == '" + faqQuestion + "')]").isNotEmpty());
        mockMvc.perform(get("/api/v1/content/prompts").with(reader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.title == 'Prompt " + suffix + "')]").isNotEmpty());
        mockMvc.perform(get("/api/v1/content/onboarding-tours").with(reader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code == 'tour_" + suffix + "')]").isNotEmpty());
        mockMvc.perform(get("/api/v1/content/seo-pages/{path}", seoPath).with(reader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("SEO " + suffix));

        mockMvc.perform(delete("/api/v1/admin/banners/{id}", bannerId).with(admin))
                .andExpect(status().isNoContent());
    }

    @Test
    void contentReviewLifecycleWorks() throws Exception {
        String suffix = suffix();
        JwtRequestPostProcessor owner = auth("review-owner-" + suffix, "studio:read", "studio:write");
        MvcResult workCreated = mockMvc.perform(post("/api/v1/studio/works")
                        .with(owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Reviewable work " + suffix + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long workId = readLong(workCreated, "$.id");

        MvcResult reviewCreated = mockMvc.perform(post("/api/v1/content-reviews")
                        .with(owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetType\":\"STUDIO_WORK\",\"targetId\":" + workId + ",\"note\":\"Please review\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();
        long reviewId = readLong(reviewCreated, "$.id");
        mockMvc.perform(post("/api/v1/content-reviews")
                        .with(owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetType\":\"STUDIO_WORK\",\"targetId\":" + workId + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONTENT_REVIEW_ALREADY_PENDING"));

        JwtRequestPostProcessor admin = admin();
        mockMvc.perform(get("/api/v1/admin/content-reviews").param("status", "PENDING").with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.id == " + reviewId + ")]").isNotEmpty());
        mockMvc.perform(get("/api/v1/admin/content-reviews/{id}", reviewId).with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.targetType").value("STUDIO_WORK"));
        mockMvc.perform(post("/api/v1/admin/content-reviews/{id}/decision", reviewId).with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVED\",\"decisionNote\":\"Looks good\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
        mockMvc.perform(post("/api/v1/admin/content-reviews/{id}/decision", reviewId).with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"REJECTED\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONTENT_REVIEW_ALREADY_DECIDED"));
        mockMvc.perform(get("/api/v1/content-reviews/mine").with(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.id == " + reviewId + ")]").isNotEmpty());
    }

    @Test
    void identityAdministrationLifecycleWorks() throws Exception {
        String suffix = suffix();
        String targetSubject = "admin-identity-target-" + suffix;
        MvcResult me = mockMvc.perform(get("/api/v1/identity/me").with(auth(targetSubject)))
                .andExpect(status().isOk())
                .andReturn();
        long userId = readLong(me, "$.id");

        JwtRequestPostProcessor admin = admin();
        mockMvc.perform(get("/api/v1/admin/users").param("query", targetSubject).with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value((int) userId))
                .andExpect(jsonPath("$.items[0].roles[0]").value("USER"));
        mockMvc.perform(get("/api/v1/admin/users/{id}", userId).with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(targetSubject));

        String roleCode = "QA_" + suffix.toUpperCase();
        MvcResult roleCreated = mockMvc.perform(post("/api/v1/admin/roles").with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + roleCode + "\",\"name\":\"QA Role\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long roleId = readLong(roleCreated, "$.id");
        mockMvc.perform(post("/api/v1/admin/roles").with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + roleCode + "\",\"name\":\"QA Role\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDENTITY_ROLE_EXISTS"));

        mockMvc.perform(put("/api/v1/admin/users/{id}/roles", userId).with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleCodes\":[\"USER\",\"" + roleCode + "\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles").value(org.hamcrest.Matchers.hasItems("USER", roleCode)));
        mockMvc.perform(delete("/api/v1/admin/roles/{id}", roleId).with(admin))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDENTITY_ROLE_IN_USE"));
        mockMvc.perform(put("/api/v1/admin/roles/{id}/permissions", roleId).with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"permissionCodes\":[\"studio:read\",\"admin:manage\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.permissionCodes").value(org.hamcrest.Matchers.hasItems("studio:read", "admin:manage")));
        mockMvc.perform(get("/api/v1/admin/permissions").with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code == 'admin:manage')]").isNotEmpty());
        mockMvc.perform(put("/api/v1/admin/roles/{id}", roleId).with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"QA Role Renamed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("QA Role Renamed"));

        mockMvc.perform(put("/api/v1/admin/users/{id}/roles", userId).with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleCodes\":[\"USER\"]}"))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/admin/roles/{id}", roleId).with(admin))
                .andExpect(status().isNoContent());
        mockMvc.perform(patch("/api/v1/admin/users/{id}/status", userId).with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DISABLED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISABLED"));
        mockMvc.perform(get("/api/v1/identity/me").with(auth(targetSubject)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("IDENTITY_USER_DISABLED"));
    }

    @Test
    void dashboardAndOperationsHealthAreAvailableToAdministrators() throws Exception {
        JwtRequestPostProcessor admin = admin();
        mockMvc.perform(get("/api/v1/admin/dashboard").with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.users").isNumber())
                .andExpect(jsonPath("$.generatedAt").isNotEmpty());
        mockMvc.perform(get("/api/v1/admin/ops/health").with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.healthy").value(true))
                .andExpect(jsonPath("$.databaseProduct").isNotEmpty())
                .andExpect(jsonPath("$.javaVersion").isNotEmpty());
        mockMvc.perform(get("/api/v1/admin/dashboard").with(auth("not-admin-dashboard-" + suffix(), "studio:read")))
                .andExpect(status().isForbidden());
    }

    @Test
    void diagnosticsReportCanBeCollectedAndReviewed() throws Exception {
        JwtRequestPostProcessor reporter = auth("diag-reporter-" + suffix());
        MvcResult created = mockMvc.perform(post("/api/v1/diagnostics/reports")
                        .with(reporter)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"severity\":\"WARN\",\"category\":\"client\",\"message\":\"Slow canvas load\",\"detailsJson\":\"{\\\"ms\\\":1200}\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.severity").value("WARN"))
                .andReturn();
        long eventId = readLong(created, "$.id");

        mockMvc.perform(post("/api/v1/diagnostics/reports")
                        .with(reporter)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"severity\":\"FATAL\",\"category\":\"client\",\"message\":\"bad\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_DIAGNOSTIC_SEVERITY"));

        JwtRequestPostProcessor admin = admin();
        mockMvc.perform(get("/api/v1/admin/diagnostics/reports").param("severity", "WARN").with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.id == " + eventId + ")]").isNotEmpty());
        mockMvc.perform(get("/api/v1/admin/diagnostics/summary").with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.WARN").isNumber());
        mockMvc.perform(delete("/api/v1/admin/diagnostics/reports/{id}", eventId).with(admin))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/admin/diagnostics/reports").with(admin))
                .andExpect(status().isOk());
    }

    private static JwtRequestPostProcessor admin() {
        return auth("admin-ops-" + suffix(), "admin:manage");
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private static long readLong(MvcResult result, String path) throws Exception {
        Number value = JsonPath.read(result.getResponse().getContentAsString(), path);
        return value.longValue();
    }
}
