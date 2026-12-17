package com.righthand.studio.service.media;

import com.righthand.model.service.model.MediaModelSpec;
import com.righthand.model.service.model.ModelCatalogService;
import com.righthand.provider.core.media.MediaProviderClient;
import com.righthand.provider.core.media.MediaProviderException;
import com.righthand.provider.core.media.MediaProviderRequest;
import com.righthand.provider.core.media.MediaProviderResult;
import com.righthand.studio.service.generation.StudioArtifactGenerationException;
import com.righthand.studio.service.generation.StudioArtifactGenerationRequest;
import com.righthand.studio.service.generation.StudioArtifactGenerator;
import com.righthand.studio.service.generation.StudioArtifactResult;
import com.righthand.studio.service.generation.StudioArtifactType;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

abstract class MediaArtifactGenerator implements StudioArtifactGenerator {
    private static final int MAX_RESULT_TEXT_LENGTH = 100_000;

    private final StudioArtifactType artifactType;
    private final String providerLabel;
    private final ModelCatalogService modelCatalogService;
    private final List<MediaProviderClient> mediaProviderClients;
    private final Environment environment;
    private final ObjectMapper objectMapper;

    MediaArtifactGenerator(
            StudioArtifactType artifactType,
            String providerLabel,
            ModelCatalogService modelCatalogService,
            List<MediaProviderClient> mediaProviderClients,
            Environment environment,
            ObjectMapper objectMapper) {
        this.artifactType = artifactType;
        this.providerLabel = providerLabel;
        this.modelCatalogService = modelCatalogService;
        this.mediaProviderClients = mediaProviderClients;
        this.environment = environment;
        this.objectMapper = objectMapper;
    }

    @Override
    public StudioArtifactType artifactType() {
        return artifactType;
    }

    @Override
    public StudioArtifactResult generate(StudioArtifactGenerationRequest request) {
        MediaModelSpec model = modelCatalogService.requireMediaModel(
                artifactType.name(), request.model().modelCode());
        MediaProviderClient client = mediaProviderClients.stream()
                .filter(candidate -> candidate.protocol().equals(model.protocol()))
                .findFirst()
                .orElseThrow(() -> new StudioArtifactGenerationException(
                        "STUDIO_MEDIA_PROVIDER_UNAVAILABLE",
                        providerLabel + " provider is unavailable."));
        MediaProviderResult result;
        try {
            result = client.generate(new MediaProviderRequest(
                    model.providerCode(),
                    model.baseUrl(),
                    resolveApiKey(model.apiKeyEnv()),
                    model.modelCode(),
                    model.capability(),
                    request.input(),
                    request.size(),
                    List.of(),
                    List.of(),
                    List.of(),
                    Map.of(),
                    model.protocolDefinitionJson()));
        } catch (MediaProviderException exception) {
            throw new StudioArtifactGenerationException(
                    exception.code(), safeProviderMessage(exception), exception);
        }
        if (result == null) {
            throw new StudioArtifactGenerationException(
                    "PROVIDER_EMPTY_RESULT", "Media provider returned no result URL.");
        }
        String resultText = StringUtils.hasText(result.text()) ? result.text() : null;
        if (resultText != null && resultText.length() > MAX_RESULT_TEXT_LENGTH) {
            throw new StudioArtifactGenerationException(
                    "PROVIDER_RESPONSE_TOO_LONG",
                    "Media provider response exceeds the allowed length.");
        }
        return new StudioArtifactResult(resultText, resultJson(result), null);
    }

    private String resolveApiKey(String envName) {
        if (!StringUtils.hasText(envName)) {
            return null;
        }
        return environment.getProperty(envName.trim());
    }

    private String resultJson(MediaProviderResult result) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("url", result.url());
        value.put("artifactType", artifactType.name());
        if (!result.metadata().isEmpty()) {
            value.put("metadata", result.metadata());
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new StudioArtifactGenerationException(
                    "STUDIO_RESULT_SERIALIZATION_FAILED",
                    "Studio artifact result could not be serialized.",
                    exception);
        }
    }

    private static String safeProviderMessage(MediaProviderException exception) {
        return StringUtils.hasText(exception.getMessage())
                ? exception.getMessage()
                : "Media provider request failed.";
    }
}
