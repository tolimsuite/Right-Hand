package com.righthand.studio.service.media;

import com.righthand.model.service.model.ModelCatalogService;
import com.righthand.provider.core.media.MediaProviderClient;
import com.righthand.studio.service.generation.StudioArtifactType;
import java.util.List;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public final class AudioArtifactGenerator extends MediaArtifactGenerator {
    public AudioArtifactGenerator(
            ModelCatalogService modelCatalogService,
            List<MediaProviderClient> mediaProviderClients,
            Environment environment,
            ObjectMapper objectMapper) {
        super(
                StudioArtifactType.AUDIO,
                "Audio",
                modelCatalogService,
                mediaProviderClients,
                environment,
                objectMapper);
    }
}
