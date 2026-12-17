package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static com.righthand.server.TestAuth.mgtAuth;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MgtOpsV2IntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void mgtManagePermissionIsSeededForManagersOnly() {
        Long permissionId = jdbcTemplate.queryForObject(
                "select id from rh_identity_permission where code = 'mgt:manage'", Long.class);
        assertThat(permissionId).isEqualTo(120L);

        List<Long> userRolePermission = jdbcTemplate.queryForList(
                "select permission_id from rh_identity_role_permission where role_id = 1 and permission_id = 120",
                Long.class);
        List<Long> mgtRolePermission = jdbcTemplate.queryForList(
                "select permission_id from rh_identity_role_permission where role_id = 2 and permission_id = 120",
                Long.class);
        assertThat(userRolePermission).isEmpty();
        assertThat(mgtRolePermission).containsExactly(120L);
    }

    @Test
    void mgtEndpointsRequireMgtManage() throws Exception {
        mockMvc.perform(get(API_PATH + "/mgt/settings"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(get(API_PATH + "/mgt/settings").with(auth("no-mgt-permission-" + suffix(), "studio:read")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(API_PATH + "/mgt/settings").with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray());
    }

    @Test
    void settingsAndDictionariesCanBeManaged() throws Exception {
        RequestPostProcessor mgt = mgt();
        String key = "site.name." + suffix();
        mockMvc.perform(put(API_PATH + "/mgt/settings/{key}", key)
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\":\"Right-Hand\",\"description\":\"Site name\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.key").value(key))
                .andExpect(jsonPath("$.value").value("Right-Hand"));

        mockMvc.perform(get(API_PATH + "/mgt/settings/{key}", key).with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value").value("Right-Hand"));
        mockMvc.perform(get(API_PATH + "/mgt/settings").param("keyword", key).with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].key").value(key));
        mockMvc.perform(delete(API_PATH + "/mgt/settings/{key}", key).with(mgt))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(API_PATH + "/mgt/settings/{key}", key).with(mgt))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MGT_SETTING_NOT_FOUND"));

        String code = "kind_" + suffix();
        MvcResult typeCreated = mockMvc.perform(post(API_PATH + "/mgt/dictionaries")
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\",\"name\":\"Kinds\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andReturn();
        long typeId = readLong(typeCreated, "$.id");
        mockMvc.perform(post(API_PATH + "/mgt/dictionaries").with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\",\"name\":\"Kinds\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MGT_DICT_TYPE_EXISTS"));

        MvcResult entryCreated = mockMvc.perform(post(API_PATH + "/mgt/dictionaries/{typeId}/entries", typeId)
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"Drama\",\"value\":\"drama\",\"sortOrder\":1,\"enabled\":true}"))
                .andExpect(status().isCreated())
                .andReturn();
        long entryId = readLong(entryCreated, "$.id");
        mockMvc.perform(get(API_PATH + "/mgt/dictionaries/{typeId}/entries", typeId).with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].value").value("drama"));
        mockMvc.perform(put(API_PATH + "/mgt/dictionary-entries/{entryId}", entryId)
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"Drama 2\",\"value\":\"drama2\",\"sortOrder\":2,\"enabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value").value("drama2"));
        mockMvc.perform(delete(API_PATH + "/mgt/dictionary-entries/{entryId}", entryId).with(mgt))
                .andExpect(status().isNoContent());
        mockMvc.perform(put(API_PATH + "/mgt/dictionaries/{typeId}", typeId)
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Kinds renamed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Kinds renamed"));
        mockMvc.perform(delete(API_PATH + "/mgt/dictionaries/{typeId}", typeId).with(mgt))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(API_PATH + "/mgt/dictionaries/{typeId}", typeId).with(mgt))
                .andExpect(status().isNotFound());
    }

    @Test
    void mgtContentCanBeManagedAndReadByAuthenticatedUsers() throws Exception {
        RequestPostProcessor mgt = mgt();
        String suffix = suffix();
        String bannerTitle = "Banner " + suffix;
        MvcResult bannerCreated = mockMvc.perform(post(API_PATH + "/mgt/banners")
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + bannerTitle + "\",\"imageUrl\":\"https://example.test/b.png\",\"enabled\":true,\"sortOrder\":0}"))
                .andExpect(status().isCreated())
                .andReturn();
        long bannerId = readLong(bannerCreated, "$.id");
        mockMvc.perform(put(API_PATH + "/mgt/banners/{id}", bannerId).with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + bannerTitle + "\",\"imageUrl\":\"https://example.test/b2.png\",\"enabled\":true,\"sortOrder\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").value("https://example.test/b2.png"));

        String faqQuestion = "FAQ " + suffix;
        MvcResult faqCreated = mockMvc.perform(post(API_PATH + "/mgt/faqs").with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"" + faqQuestion + "\",\"answer\":\"Answer\",\"enabled\":true,\"sortOrder\":0}"))
                .andExpect(status().isCreated()).andReturn();
        readLong(faqCreated, "$.id");

        MvcResult promptCreated = mockMvc.perform(post(API_PATH + "/mgt/prompts").with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Prompt " + suffix + "\",\"content\":\"Write a story\",\"enabled\":true}"))
                .andExpect(status().isCreated()).andReturn();
        readLong(promptCreated, "$.id");

        mockMvc.perform(post(API_PATH + "/mgt/onboarding-tours").with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"tour_" + suffix + "\",\"title\":\"Welcome\",\"stepsJson\":\"[]\",\"enabled\":true,\"sortOrder\":0}"))
                .andExpect(status().isCreated());
        String seoPath = "seo-" + suffix;
        mockMvc.perform(post(API_PATH + "/mgt/seo-pages").with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"path\":\"" + seoPath + "\",\"title\":\"SEO " + suffix + "\",\"enabled\":true}"))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"));

        RequestPostProcessor reader = auth("content-reader-" + suffix);
        mockMvc.perform(get(API_PATH + "/content/banners").with(reader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.title == '" + bannerTitle + "')].imageUrl").value("https://example.test/b2.png"));
        mockMvc.perform(get(API_PATH + "/content/faqs").with(reader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.question == '" + faqQuestion + "')]").isNotEmpty());
        mockMvc.perform(get(API_PATH + "/content/prompts").with(reader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.title == 'Prompt " + suffix + "')]").isNotEmpty());
        mockMvc.perform(get(API_PATH + "/content/onboarding-tours").with(reader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code == 'tour_" + suffix + "')]").isNotEmpty());
        mockMvc.perform(get(API_PATH + "/content/seo-pages/{path}", seoPath).with(reader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("SEO " + suffix));

        mockMvc.perform(delete(API_PATH + "/mgt/banners/{id}", bannerId).with(mgt))
                .andExpect(status().isNoContent());
    }

    @Test
    void contentReviewLifecycleWorks() throws Exception {
        String suffix = suffix();
        RequestPostProcessor owner = auth("review-owner-" + suffix, "studio:read", "studio:write");
        MvcResult workCreated = mockMvc.perform(post(API_PATH + "/studio/works")
                        .with(owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Reviewable work " + suffix + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long workId = readLong(workCreated, "$.id");

        MvcResult reviewCreated = mockMvc.perform(post(API_PATH + "/content-reviews")
                        .with(owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetType\":\"STUDIO_WORK\",\"targetId\":" + workId + ",\"note\":\"Please review\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();
        long reviewId = readLong(reviewCreated, "$.id");
        mockMvc.perform(post(API_PATH + "/content-reviews")
                        .with(owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetType\":\"STUDIO_WORK\",\"targetId\":" + workId + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONTENT_REVIEW_ALREADY_PENDING"));

        RequestPostProcessor mgt = mgt();
        mockMvc.perform(get(API_PATH + "/mgt/content-reviews").param("status", "PENDING").with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.id == " + reviewId + ")]").isNotEmpty());
        mockMvc.perform(get(API_PATH + "/mgt/content-reviews/{id}", reviewId).with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.targetType").value("STUDIO_WORK"));
        mockMvc.perform(post(API_PATH + "/mgt/content-reviews/{id}/decision", reviewId).with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVED\",\"decisionNote\":\"Looks good\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
        mockMvc.perform(post(API_PATH + "/mgt/content-reviews/{id}/decision", reviewId).with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"REJECTED\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONTENT_REVIEW_ALREADY_DECIDED"));
        mockMvc.perform(get(API_PATH + "/content-reviews/mine").with(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.id == " + reviewId + ")]").isNotEmpty());
    }

    @Test
    void identityManagementLifecycleWorks() throws Exception {
        String suffix = suffix();
        String targetSubject = "mgt-identity-target-" + suffix;
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(auth(targetSubject)))
                .andExpect(status().isOk())
                .andReturn();
        long userId = readLong(me, "$.id");

        RequestPostProcessor mgt = mgt();
        mockMvc.perform(get(API_PATH + "/mgt/users").param("query", targetSubject).with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value((int) userId))
                .andExpect(jsonPath("$.items[0].roles[0]").value("USER"))
                .andExpect(jsonPath("$.items[0].userType").value("user"));
        mockMvc.perform(get(API_PATH + "/mgt/users/{id}", userId).with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(targetSubject));

        String roleCode = "QA_" + suffix.toUpperCase();
        MvcResult roleCreated = mockMvc.perform(post(API_PATH + "/mgt/roles").with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + roleCode + "\",\"name\":\"QA Role\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long roleId = readLong(roleCreated, "$.id");
        mockMvc.perform(post(API_PATH + "/mgt/roles").with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + roleCode + "\",\"name\":\"QA Role\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDENTITY_ROLE_EXISTS"));

        mockMvc.perform(put(API_PATH + "/mgt/users/{id}/roles", userId).with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleCodes\":[\"USER\",\"" + roleCode + "\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles").value(org.hamcrest.Matchers.hasItems("USER", roleCode)));
        mockMvc.perform(delete(API_PATH + "/mgt/roles/{id}", roleId).with(mgt))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDENTITY_ROLE_IN_USE"));
        mockMvc.perform(put(API_PATH + "/mgt/roles/{id}/permissions", roleId).with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"permissionCodes\":[\"studio:read\",\"mgt:manage\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.permissionCodes").value(org.hamcrest.Matchers.hasItems("studio:read", "mgt:manage")));
        mockMvc.perform(get(API_PATH + "/mgt/permissions").with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code == 'mgt:manage')]").isNotEmpty());
        mockMvc.perform(put(API_PATH + "/mgt/roles/{id}", roleId).with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"QA Role Renamed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("QA Role Renamed"));

        mockMvc.perform(put(API_PATH + "/mgt/users/{id}/roles", userId).with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleCodes\":[\"USER\"]}"))
                .andExpect(status().isOk());
        mockMvc.perform(delete(API_PATH + "/mgt/roles/{id}", roleId).with(mgt))
                .andExpect(status().isNoContent());
        mockMvc.perform(patch(API_PATH + "/mgt/users/{id}/status", userId).with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DISABLED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISABLED"));
        mockMvc.perform(get(API_PATH + "/identity/me").with(auth(targetSubject)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("IDENTITY_USER_DISABLED"));
    }

    @Test
    void dashboardAndOperationsHealthAreAvailableToManagers() throws Exception {
        RequestPostProcessor mgt = mgt();
        mockMvc.perform(get(API_PATH + "/mgt/dashboard").with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.users").isNumber())
                .andExpect(jsonPath("$.generatedAt").isNotEmpty());
        mockMvc.perform(get(API_PATH + "/mgt/ops/health").with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.healthy").value(true))
                .andExpect(jsonPath("$.databaseProduct").isNotEmpty())
                .andExpect(jsonPath("$.javaVersion").isNotEmpty());
        mockMvc.perform(get(API_PATH + "/mgt/dashboard").with(auth("not-mgt-dashboard-" + suffix(), "studio:read")))
                .andExpect(status().isForbidden());
    }

    @Test
    void diagnosticsReportCanBeCollectedAndReviewed() throws Exception {
        RequestPostProcessor reporter = auth("diag-reporter-" + suffix());
        MvcResult created = mockMvc.perform(post(API_PATH + "/diagnostics/reports")
                        .with(reporter)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"severity\":\"WARN\",\"category\":\"client\",\"message\":\"Slow canvas load\",\"detailsJson\":\"{\\\"ms\\\":1200}\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.severity").value("WARN"))
                .andReturn();
        long eventId = readLong(created, "$.id");

        mockMvc.perform(post(API_PATH + "/diagnostics/reports")
                        .with(reporter)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"severity\":\"FATAL\",\"category\":\"client\",\"message\":\"bad\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_DIAGNOSTIC_SEVERITY"));

        RequestPostProcessor mgt = mgt();
        mockMvc.perform(get(API_PATH + "/mgt/diagnostics/reports").param("severity", "WARN").with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.id == " + eventId + ")]").isNotEmpty());
        mockMvc.perform(get(API_PATH + "/mgt/diagnostics/summary").with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.WARN").isNumber());
        mockMvc.perform(delete(API_PATH + "/mgt/diagnostics/reports/{id}", eventId).with(mgt))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(API_PATH + "/mgt/diagnostics/reports").with(mgt))
                .andExpect(status().isOk());
    }

    private static RequestPostProcessor mgt() {
        return mgtAuth("mgt-ops-" + suffix(), "mgt:manage");
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private static long readLong(MvcResult result, String path) throws Exception {
        Number value = JsonPath.read(result.getResponse().getContentAsString(), path);
        return value.longValue();
    }
}
