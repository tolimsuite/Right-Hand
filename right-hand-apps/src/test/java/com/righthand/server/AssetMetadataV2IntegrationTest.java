package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AssetMetadataV2IntegrationTest {
    private static final Path STORAGE_ROOT = createStorageRoot();
    private static final byte[] IMAGE_BYTES = "right-hand-uploaded-image-v2".getBytes(UTF_8);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void assetProperties(DynamicPropertyRegistry registry) {
        registry.add(
                "spring.datasource.url",
                () -> "jdbc:h2:mem:right_hand_asset_metadata_v2;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        registry.add("right-hand.asset.download-enabled", () -> "false");
        registry.add("right-hand.asset.cleanup-enabled", () -> "false");
        registry.add("right-hand.asset.storage-root", () -> STORAGE_ROOT.toString());
        registry.add("right-hand.asset.max-upload-bytes", () -> "1024");
    }

    @AfterAll
    static void removeStorage() throws IOException {
        if (!Files.exists(STORAGE_ROOT)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(STORAGE_ROOT)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }

    @Test
    void uploadMetadataCategoryListAndContentFlow() throws Exception {
        TestActor actor = createActor(
                "asset-v2-flow", "asset:upload", "asset:write", "asset:read", "asset:category:write");
        long categoryId = createCategory(actor, "Characters", "ASSET", "characters");

        MockMultipartFile file = new MockMultipartFile("file", "hero.png", "image/png", IMAGE_BYTES);
        MvcResult uploaded = mockMvc.perform(multipart(API_PATH + "/assets/upload")
                        .file(file)
                        .param("kind", "IMAGE")
                        .param("categoryId", String.valueOf(categoryId))
                        .param("tags", "hero", "portrait")
                        .param("description", "Hero portrait")
                        .with(actor.caller()))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.kind").value("IMAGE"))
                .andExpect(jsonPath("$.contentType").value("image/png"))
                .andExpect(jsonPath("$.sizeBytes").value(IMAGE_BYTES.length))
                .andExpect(jsonPath("$.hasLocalContent").value(true))
                .andExpect(jsonPath("$.categoryId").value((int) categoryId))
                .andExpect(jsonPath("$.categoryName").value("Characters"))
                .andExpect(jsonPath("$.originalFileName").value("hero.png"))
                .andExpect(jsonPath("$.description").value("Hero portrait"))
                .andExpect(jsonPath("$.source").value("UPLOAD"))
                .andReturn();
        long assetId = readLong(uploaded, "$.id");
        assertThat(readString(uploaded, "$.url")).isEqualTo(API_PATH + "/assets/" + assetId + "/content");

        String body = uploaded.getResponse().getContentAsString();
        String storageKey = jdbcTemplate.queryForObject(
                "select storage_key from rh_asset where id = ?", String.class, assetId);
        assertThat(storageKey).isNotBlank();
        assertThat(body).doesNotContain(storageKey);
        assertThat(Files.readAllBytes(STORAGE_ROOT.resolve(storageKey))).isEqualTo(IMAGE_BYTES);
        assertThat(jdbcTemplate.queryForObject(
                "select original_file_name from rh_asset where id = ?", String.class, assetId))
                .isEqualTo("hero.png");
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from rh_asset_tag where asset_id = ?", Integer.class, assetId))
                .isEqualTo(2);

        mockMvc.perform(get(API_PATH + "/assets/{assetId}", assetId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categoryName").value("Characters"))
                .andExpect(jsonPath("$.tags.length()").value(2))
                .andExpect(jsonPath("$.updatedAt").isNotEmpty());
        mockMvc.perform(get(API_PATH + "/assets/{assetId}/content", assetId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(content().bytes(IMAGE_BYTES));

        mockMvc.perform(get(API_PATH + "/asset-center/assets")
                        .param("categoryId", String.valueOf(categoryId))
                        .param("kind", "IMAGE")
                        .param("tag", "portrait")
                        .param("keyword", "hero")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) assetId))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.page").value(0));
        mockMvc.perform(get(API_PATH + "/assets")
                        .param("tag", "portrait")
                        .param("keyword", "hero")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(get(API_PATH + "/asset-center/assets/{assetId}", assetId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categoryId").value((int) categoryId));

        MvcResult tree = mockMvc.perform(get(API_PATH + "/asset-center/categories/tree")
                        .param("categoryType", "ASSET")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andReturn();
        List<Number> counts = JsonPath.read(
                tree.getResponse().getContentAsString(),
                "$.items[?(@.id == " + categoryId + ")].assetCount");
        assertThat(counts).hasSize(1);
        assertThat(counts.get(0).longValue()).isEqualTo(1L);

        mockMvc.perform(patch(API_PATH + "/assets/{assetId}/metadata", assetId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"IMAGE\",\"tags\":[\"hero\",\"changed\"],"
                                + "\"description\":\"Updated description\",\"originalFileName\":\"hero-v2.png\"}")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Updated description"))
                .andExpect(jsonPath("$.originalFileName").value("hero-v2.png"))
                .andExpect(jsonPath("$.tags.length()").value(2));
        mockMvc.perform(get(API_PATH + "/asset-center/assets")
                        .param("tag", "changed")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(get(API_PATH + "/asset-center/assets")
                        .param("tag", "portrait")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));

        mockMvc.perform(patch(API_PATH + "/assets/{assetId}/metadata", assetId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clearCategory\":true}")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categoryId").doesNotExist());
        assertThat(jdbcTemplate.queryForObject(
                "select category_id from rh_asset where id = ?", Long.class, assetId)).isNull();
    }

    @Test
    void assetCategoryCrudAndConflictRules() throws Exception {
        TestActor actor = createActor(
                "asset-v2-categories", "asset:upload", "asset:write", "asset:read", "asset:category:write");
        long rootId = createCategory(actor, "Props", "ASSET", "props");
        mockMvc.perform(get(API_PATH + "/asset-categories/{categoryId}", rootId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Props"))
                .andExpect(jsonPath("$.ownerUserId").value((int) actor.userId()));
        mockMvc.perform(patch(API_PATH + "/asset-categories/{categoryId}", rootId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Props v2\",\"sortOrder\":5}")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Props v2"))
                .andExpect(jsonPath("$.sortOrder").value(5));
        mockMvc.perform(post(API_PATH + "/asset-categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Props duplicate\",\"categoryType\":\"ASSET\","
                                + "\"code\":\"props\"}")
                        .with(actor.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSET_CATEGORY_CODE_EXISTS"));

        MvcResult child = mockMvc.perform(post(API_PATH + "/asset-categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Wooden props\",\"categoryType\":\"ASSET\","
                                + "\"code\":\"wooden_props\",\"parentId\":" + rootId + "}")
                        .with(actor.caller()))
                .andExpect(status().isCreated())
                .andReturn();
        long childId = readLong(child, "$.id");
        mockMvc.perform(delete(API_PATH + "/asset-categories/{categoryId}", rootId).with(actor.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSET_CATEGORY_HAS_CHILDREN"));

        MockMultipartFile file = new MockMultipartFile("file", "prop.png", "image/png", IMAGE_BYTES);
        MvcResult uploaded = mockMvc.perform(multipart(API_PATH + "/assets/upload")
                        .file(file)
                        .param("categoryId", String.valueOf(childId))
                        .with(actor.caller()))
                .andExpect(status().isCreated())
                .andReturn();
        long assetId = readLong(uploaded, "$.id");
        mockMvc.perform(delete(API_PATH + "/asset-categories/{categoryId}", childId).with(actor.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSET_CATEGORY_IN_USE"));
        mockMvc.perform(patch(API_PATH + "/assets/{assetId}/metadata", assetId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clearCategory\":true}")
                        .with(actor.caller()))
                .andExpect(status().isOk());
        mockMvc.perform(delete(API_PATH + "/asset-categories/{categoryId}", childId).with(actor.caller()))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete(API_PATH + "/asset-categories/{categoryId}", rootId).with(actor.caller()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(API_PATH + "/asset-categories/{categoryId}", rootId).with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSET_CATEGORY_NOT_FOUND"));

        Long systemCategoryId = jdbcTemplate.queryForObject(
                "select id from rh_asset_category where owner_user_id = 0 and category_type = 'ASSET'"
                        + " and code = 'role'",
                Long.class);
        mockMvc.perform(patch(API_PATH + "/asset-categories/{categoryId}", systemCategoryId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hacked\"}")
                        .with(actor.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ASSET_CATEGORY_ACCESS_DENIED"));

        TestActor mgt = createActorForSubject(
                "mgt-subject", "asset:read", "asset:category:write");
        mockMvc.perform(post(API_PATH + "/asset-categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"System category v2\",\"categoryType\":\"ASSET\","
                                + "\"system\":true,\"code\":\"system_v2\"}")
                        .with(mgt.caller()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ownerUserId").value(0));
    }

    @Test
    void assetUploadValidationAndPermissionFailures() throws Exception {
        TestActor actor = createActor(
                "asset-v2-validation", "asset:upload", "asset:write", "asset:read", "asset:category:write");

        mockMvc.perform(multipart(API_PATH + "/assets/upload")
                        .file(new MockMultipartFile("file", "ok.png", "image/png", IMAGE_BYTES))
                        .with(auth("asset-v2-no-permission-" + UUID.randomUUID())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(API_PATH + "/asset-center/assets"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(multipart(API_PATH + "/assets/upload")
                        .file(new MockMultipartFile("file", "bad.bin", "application/x-msdownload", IMAGE_BYTES))
                        .with(actor.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_ASSET_CONTENT_TYPE"));
        mockMvc.perform(multipart(API_PATH + "/assets/upload")
                        .file(new MockMultipartFile("file", "image.png", "image/png", IMAGE_BYTES))
                        .param("kind", "VIDEO")
                        .with(actor.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ASSET_KIND_CONTENT_TYPE_MISMATCH"));
        mockMvc.perform(multipart(API_PATH + "/assets/upload")
                        .file(new MockMultipartFile("file", "big.png", "image/png", new byte[1025]))
                        .with(actor.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ASSET_UPLOAD_TOO_LARGE"));
        mockMvc.perform(multipart(API_PATH + "/assets/upload")
                        .file(new MockMultipartFile("file", "empty.png", "image/png", new byte[0]))
                        .with(actor.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ASSET_UPLOAD_EMPTY"));
        mockMvc.perform(multipart(API_PATH + "/assets/upload")
                        .file(new MockMultipartFile("file", "orphan.png", "image/png", IMAGE_BYTES))
                        .param("categoryId", "999999")
                        .with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSET_CATEGORY_NOT_FOUND"));
        mockMvc.perform(get(API_PATH + "/asset-center/assets").param("size", "101").with(actor.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
        mockMvc.perform(get(API_PATH + "/asset-center/assets/999999").with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSET_NOT_FOUND"));

        MvcResult uploaded = mockMvc.perform(multipart(API_PATH + "/assets/upload")
                        .file(new MockMultipartFile("file", "owned.png", "image/png", IMAGE_BYTES))
                        .with(actor.caller()))
                .andExpect(status().isCreated())
                .andReturn();
        long assetId = readLong(uploaded, "$.id");
        TestActor other = createActor("asset-v2-other", "asset:write", "asset:read");
        mockMvc.perform(patch(API_PATH + "/assets/{assetId}/metadata", assetId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"not allowed\"}")
                        .with(other.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ASSET_ACCESS_DENIED"));
        TestActor reader = createActor("asset-v2-reader", "asset:read");
        mockMvc.perform(multipart(API_PATH + "/assets/upload")
                        .file(new MockMultipartFile("file", "reader.png", "image/png", IMAGE_BYTES))
                        .with(reader.caller()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(API_PATH + "/asset-center/assets/{assetId}", assetId).with(reader.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ASSET_ACCESS_DENIED"));
    }

    @Test
    void customAssetCrudFlowAndValidation() throws Exception {
        TestActor actor = createActor(
                "asset-v2-custom", "asset:read", "asset:custom:write", "asset:upload");
        mockMvc.perform(get(API_PATH + "/custom-assets/types").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(7))
                .andExpect(jsonPath("$.items[0].code").isNotEmpty());

        MvcResult created = mockMvc.perform(post(API_PATH + "/custom-assets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assetType\":\"reference_character\",\"assetName\":\"Hero\","
                                + "\"personalityDesc\":\"Stoic\",\"promptText\":\"hero prompt\","
                                + "\"imageUrl\":\"https://cdn.example.test/hero.png\",\"remark\":\"note\"}")
                        .with(actor.caller()))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.assetName").value("Hero"))
                .andExpect(jsonPath("$.sourceType").value("USER"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andReturn();
        long customId = readLong(created, "$.id");

        mockMvc.perform(get(API_PATH + "/custom-assets/{customAssetId}", customId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.personalityDesc").value("Stoic"));
        mockMvc.perform(patch(API_PATH + "/custom-assets/{customAssetId}", customId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assetName\":\"Hero v2\",\"status\":\"DISABLED\"}")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assetName").value("Hero v2"))
                .andExpect(jsonPath("$.status").value("DISABLED"));
        mockMvc.perform(get(API_PATH + "/custom-assets")
                        .param("assetType", "reference_character")
                        .param("keyword", "Hero v2")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(post(API_PATH + "/custom-assets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assetType\":\"unknown\",\"assetName\":\"Bad\"}")
                        .with(actor.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CUSTOM_ASSET_TYPE"));
        mockMvc.perform(post(API_PATH + "/custom-assets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assetType\":\"style\",\"assetName\":\"Missing asset\","
                                + "\"assetId\":999999}")
                        .with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSET_NOT_FOUND"));
        TestActor other = createActor("asset-v2-custom-other", "asset:read");
        mockMvc.perform(get(API_PATH + "/custom-assets/{customAssetId}", customId).with(other.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CUSTOM_ASSET_ACCESS_DENIED"));
        mockMvc.perform(delete(API_PATH + "/custom-assets/{customAssetId}", customId).with(actor.caller()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(API_PATH + "/custom-assets/{customAssetId}", customId).with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CUSTOM_ASSET_NOT_FOUND"));
    }

    private long createCategory(TestActor actor, String name, String type, String code) throws Exception {
        MvcResult result = mockMvc.perform(post(API_PATH + "/asset-categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"categoryType\":\"" + type + "\","
                                + "\"code\":\"" + code + "\"}")
                        .with(actor.caller()))
                .andExpect(status().isCreated())
                .andReturn();
        return readLong(result, "$.id");
    }

    private TestActor createActor(String prefix, String... permissions) throws Exception {
        String subject = prefix + "-" + UUID.randomUUID();
        return createActorForSubject(subject, permissions);
    }

    private TestActor createActorForSubject(String subject, String... permissions) throws Exception {
        RequestPostProcessor caller = auth(subject, permissions);
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        Number userId = JsonPath.read(me.getResponse().getContentAsString(), "$.id");
        return new TestActor(caller, userId.longValue());
    }

    private static long readLong(MvcResult result, String path) throws Exception {
        Number value = JsonPath.read(result.getResponse().getContentAsString(), path);
        return value.longValue();
    }

    private static String readString(MvcResult result, String path) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), path);
    }

    private static Path createStorageRoot() {
        try {
            return Files.createTempDirectory("right-hand-asset-metadata-v2-storage-");
        } catch (IOException exception) {
            throw new IllegalStateException("Temporary asset storage directory could not be created.", exception);
        }
    }

    private record TestActor(RequestPostProcessor caller, long userId) {
    }
}
