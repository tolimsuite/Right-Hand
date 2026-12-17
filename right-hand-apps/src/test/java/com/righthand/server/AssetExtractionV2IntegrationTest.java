package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.generation.service.ImageGenerationDispatcher;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import com.righthand.provider.core.image.ImageProviderClient;
import com.righthand.provider.core.image.ImageProviderRequest;
import com.righthand.provider.core.image.ImageProviderResult;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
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
@Import(AssetExtractionV2IntegrationTest.TestProviderConfiguration.class)
class AssetExtractionV2IntegrationTest {
    private static final String PROVIDER_PROTOCOL = "extraction-v2-image-test";
    private static final String RESULT_IMAGE_URL = "https://cdn.example.test/extraction-result.png";
    private static final Path STORAGE_ROOT = createStorageRoot();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ImageGenerationDispatcher imageGenerationDispatcher;

    @Autowired
    private AiModelRepository modelRepository;

    @Autowired
    private ModelProviderRepository providerRepository;

    @DynamicPropertySource
    static void assetProperties(DynamicPropertyRegistry registry) {
        registry.add(
                "spring.datasource.url",
                () -> "jdbc:h2:mem:right_hand_asset_extraction_v2;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        registry.add("right-hand.asset.download-enabled", () -> "false");
        registry.add("right-hand.asset.cleanup-enabled", () -> "false");
        registry.add("right-hand.asset.storage-root", () -> STORAGE_ROOT.toString());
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
    void estimateAndParallelExtractionPersistJobsWithExplicitUnavailableExecutor() throws Exception {
        TestActor actor = createActor(
                "extract-v2-parallel",
                "asset:extract",
                "asset:extract:read",
                "asset:read",
                "asset:upload");
        mockMvc.perform(post(API_PATH + "/asset-extractions/estimate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectId\":5,\"episodeId\":1,"
                                + "\"extractTypes\":[\"character\",\"prop\"],"
                                + "\"extractScope\":\"EPISODE_INCREMENTAL\"}")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestedTypeCount").value(2))
                .andExpect(jsonPath("$.extractTypes[0]").value("character"))
                .andExpect(jsonPath("$.extractScope").value("EPISODE_INCREMENTAL"))
                .andExpect(jsonPath("$.existingAssetCount").value(0))
                .andExpect(jsonPath("$.note").isNotEmpty());
        mockMvc.perform(post(API_PATH + "/asset-extractions/estimate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectId\":5}")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestedTypeCount").value(3));

        MvcResult submitted = mockMvc.perform(post(API_PATH + "/asset-extractions/parallel")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectId\":5,\"episodeId\":1,"
                                + "\"extractTypes\":[\"character\"],"
                                + "\"extractScope\":\"EPISODE_INCREMENTAL\"}")
                        .with(actor.caller()))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.jobType").value("PARALLEL_EXTRACT"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.errorCode").value("ASSET_EXTRACTION_EXECUTOR_UNAVAILABLE"))
                .andExpect(jsonPath("$.errorMessage").isNotEmpty())
                .andReturn();
        long jobId = readLong(submitted, "$.id");
        mockMvc.perform(get(API_PATH + "/asset-extractions/{jobId}", jobId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) jobId))
                .andExpect(jsonPath("$.projectId").value(5));
        mockMvc.perform(get(API_PATH + "/asset-extractions")
                        .param("jobType", "PARALLEL_EXTRACT")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));

        mockMvc.perform(post(API_PATH + "/asset-extractions/parallel")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectId\":5,\"extractTypes\":[\"dragon\"]}")
                        .with(actor.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_EXTRACT_TYPE"));
        mockMvc.perform(post(API_PATH + "/asset-extractions/estimate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
                        .with(actor.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mockMvc.perform(post(API_PATH + "/asset-extractions/parallel")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectId\":5}")
                        .with(auth("extract-v2-no-permission-" + UUID.randomUUID())))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(API_PATH + "/asset-extractions/{jobId}", jobId))
                .andExpect(status().isUnauthorized());

        TestActor other = createActor("extract-v2-other", "asset:extract:read");
        mockMvc.perform(get(API_PATH + "/asset-extractions/{jobId}", jobId).with(other.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ASSET_EXTRACTION_ACCESS_DENIED"));
    }

    @Test
    void formGeneratePersistsJobAndValidatesOwnedAssets() throws Exception {
        TestActor actor = createActor(
                "extract-v2-form", "asset:extract", "asset:extract:read", "asset:upload");
        MvcResult upload = mockMvc.perform(multipart(API_PATH + "/assets/upload")
                        .file(new MockMultipartFile("file", "form.png", "image/png", "form-image".getBytes(UTF_8)))
                        .with(actor.caller()))
                .andExpect(status().isCreated())
                .andReturn();
        long assetId = readLong(upload, "$.id");

        mockMvc.perform(post(API_PATH + "/asset-extractions/forms/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assetIds\":[" + assetId + "],\"agentCode\":\"form_agent\","
                                + "\"modelCode\":\"some-text-model\"}")
                        .with(actor.caller()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.jobType").value("FORM_GENERATE"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.errorCode").value("ASSET_EXTRACTION_EXECUTOR_UNAVAILABLE"));
        mockMvc.perform(post(API_PATH + "/asset-extractions/forms/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assetIds\":[999999],\"agentCode\":\"form_agent\"}")
                        .with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSET_NOT_FOUND"));
        mockMvc.perform(post(API_PATH + "/asset-extractions/forms/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assetIds\":[]}")
                        .with(actor.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void imageGenerationFlowsDispatchToGenerationAndCompleteThroughEvents() throws Exception {
        TestActor actor = createActor(
                "extract-v2-dispatch", "asset:extract", "asset:extract:read", "asset:upload");
        String modelCode = createImageModel();

        MvcResult submitted = mockMvc.perform(post(API_PATH + "/asset-extractions/forms/generate-creation-image")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"formId\":11,\"prompt\":\"A blue hero in a forest\","
                                + "\"modelCode\":\"" + modelCode + "\",\"aspectRatio\":\"16:9\","
                                + "\"imageCount\":1}")
                        .with(actor.caller()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.jobType").value("EDIT_CHAT_IMAGE"))
                .andExpect(jsonPath("$.status").value("DISPATCHED"))
                .andExpect(jsonPath("$.generationTaskIds.length()").value(1))
                .andReturn();
        long jobId = readLong(submitted, "$.id");
        Number generationTaskId = JsonPath.read(
                submitted.getResponse().getContentAsString(), "$.generationTaskIds[0]");

        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from rh_image_generation_task where id = ?",
                Integer.class,
                generationTaskId.longValue())).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from rh_asset_extraction_generation where job_id = ?",
                Integer.class,
                jobId)).isEqualTo(1);

        assertThat(imageGenerationDispatcher.dispatchTask(generationTaskId.longValue())).isTrue();

        mockMvc.perform(get(API_PATH + "/asset-extractions/{jobId}", jobId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.finishedAt").isNotEmpty())
                .andExpect(jsonPath("$.errorCode").doesNotExist());
        String resultData = jdbcTemplate.queryForObject(
                "select result_data from rh_asset_extraction_job where id = ?", String.class, jobId);
        assertThat(resultData).isNotBlank();
        assertThat(jdbcTemplate.queryForObject(
                "select status from rh_asset_extraction_generation where job_id = ?",
                String.class,
                jobId)).isEqualTo("SUCCEEDED");

        MvcResult unknownModel = mockMvc.perform(post(API_PATH + "/asset-extractions/forms/generate-image")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"formIds\":[11],\"modelCode\":\"missing-model-" + UUID.randomUUID() + "\"}")
                        .with(actor.caller()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.errorCode").value("ASSET_GENERATION_SUBMISSION_FAILED"))
                .andReturn();
        assertThat(unknownModel.getResponse().getContentAsString()).contains("MODEL_NOT_FOUND");

        mockMvc.perform(post(API_PATH + "/asset-extractions/forms/generate-multi-view-image")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"formId\":11,\"modelCode\":\"" + modelCode + "\"}")
                        .with(actor.caller()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DISPATCHED"));
    }

    private String createImageModel() {
        Instant now = Instant.now();
        String suffix = UUID.randomUUID().toString().replace("-", "");
        ModelProviderEntity provider = providerRepository.save(new ModelProviderEntity(
                "extract-provider-" + suffix,
                "Extraction test provider",
                PROVIDER_PROTOCOL,
                "http://provider.invalid",
                null,
                true,
                now));
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                provider.getId(),
                "extract-model-" + suffix,
                "Extraction test model",
                "IMAGE",
                new BigDecimal("0.0000"),
                true,
                now));
        return model.getModelCode();
    }

    private TestActor createActor(String prefix, String... permissions) throws Exception {
        String subject = prefix + "-" + UUID.randomUUID();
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

    private static Path createStorageRoot() {
        try {
            return Files.createTempDirectory("right-hand-asset-extraction-v2-storage-");
        } catch (IOException exception) {
            throw new IllegalStateException("Temporary asset storage directory could not be created.", exception);
        }
    }

    @TestConfiguration
    static class TestProviderConfiguration {
        @Bean
        ImageProviderClient extractionV2ImageProviderClient() {
            return new ImageProviderClient() {
                @Override
                public String protocol() {
                    return PROVIDER_PROTOCOL;
                }

                @Override
                public ImageProviderResult generate(ImageProviderRequest request) {
                    return new ImageProviderResult(RESULT_IMAGE_URL);
                }
            };
        }
    }

    private record TestActor(RequestPostProcessor caller, long userId) {
    }
}
