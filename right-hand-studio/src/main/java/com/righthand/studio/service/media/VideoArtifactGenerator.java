package com.righthand.studio.service.media;

import com.righthand.model.service.model.ModelCatalogService;
import com.righthand.provider.core.media.MediaProviderClient;
import com.righthand.studio.service.generation.StudioArtifactType;
import java.util.List;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public final class VideoArtifactGenerator extends MediaArtifactGenerator {
    public VideoArtifactGenerator(
            ModelCatalogService modelCatalogService,
            List<MediaProviderClient> mediaProviderClients,
            Environment environment,
            ObjectMapper objectMapper) {
        super(
                StudioArtifactType.VIDEO,
                "Video",
                modelCatalogService,
                mediaProviderClients,
                environment,
                objectMapper);
    }
}
