package cn.tolim.righthand.application.core.previz.service;

import cn.tolim.righthand.application.core.previz.workspace.PrevizFileContentStore;
import cn.tolim.righthand.application.core.runtime.mapper.*;
import java.io.IOException;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;

@Configuration
@ConditionalOnProperty(prefix = "right-hand.previz.resources", name = "enabled", havingValue = "true")
public class PrevizResourceConfiguration {
    @Bean
    public PrevizResourceProcess previzResourceProcess(
            @Value("${right-hand.previz.local-worker.node}") String node,
            @Value("${right-hand.previz.resources.entry}") String entry,
            @Value("${right-hand.previz.resources.profile}") String profile,
            @Value("${right-hand.previz.resources.requests-root}") String root)
            throws IOException {
        return new PrevizResourceProcess(Path.of(node), Path.of(entry), Path.of(profile), Path.of(root));
    }

    @Bean
    public PrevizResourceInspectionService previzResourceInspectionService(
            PrevizProjectService projects,
            PrevizResourceDownloader downloader,
            PrevizResourceProcess process,
            PrevizReferenceImageStore images,
            @Value("${right-hand.previz.source-root}") String root,
            @Value("${right-hand.previz.resources.stored-quota-bytes:1073741824}") long quota,
            @Value("${right-hand.previz.resources.maximum-stored-objects:8192}") int count)
            throws IOException {
        return new PrevizResourceInspectionService(
                projects,
                downloader,
                process,
                images,
                new PrevizFileContentStore(
                        Path.of(root).resolve(".reference-resources"), projects, quota, count, 32 * 1024 * 1024));
    }

    @Bean
    public PrevizResourceToolProvider previzResourceToolProvider(
            PrevizResourceInspectionService resources, PrevizProjectService projects) {
        return new PrevizResourceToolProvider(resources, projects);
    }

    @Bean
    public PrevizResourceMediaAdapter previzResourceMediaAdapter(
            RightHandRuntimeRunMapper runs,
            RightHandRuntimeRunStepMapper steps,
            PrevizImageReferenceAdapter images,
            PrevizProjectService projects) {
        return new PrevizResourceMediaAdapter(runs, steps, images, projects);
    }
}
