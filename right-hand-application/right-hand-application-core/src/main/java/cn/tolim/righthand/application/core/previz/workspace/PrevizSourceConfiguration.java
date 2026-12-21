package cn.tolim.righthand.application.core.previz.workspace;

import cn.tolim.righthand.application.core.previz.mapper.PrevizWorkspaceMapper;
import cn.tolim.righthand.application.core.previz.service.PrevizArtifactService;
import cn.tolim.righthand.application.core.previz.service.PrevizDocumentStore;
import cn.tolim.righthand.application.core.previz.service.PrevizDocumentValidator;
import cn.tolim.righthand.application.core.previz.service.PrevizProjectService;
import cn.tolim.righthand.application.core.previz.service.PrevizWorkspaceState;
import cn.tolim.righthand.support.i18n.Messages;
import java.io.IOException;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Configuration
@ConditionalOnProperty(prefix = "right-hand.previz", name = "enabled", havingValue = "true")
public class PrevizSourceConfiguration {
    @Bean
    public PrevizStoragePolicy previzStoragePolicy(cn.tolim.righthand.core.service.ISysConfigService configs) {
        return (key, fallback) -> key.parse(configs.selectConfigByKey(key.configKey()), fallback);
    }

    @Bean
    public PrevizWorkspaceFiles previzWorkspaceFiles(
            @Value("${right-hand.previz.source-root}") String root,
            PrevizProjectService access,
            @Value("${right-hand.previz.files.maximum-files:5000}") int count,
            @Value("${right-hand.previz.files.active-quota-bytes:536870912}") long quota,
            @Value("${right-hand.previz.files.stored-quota-bytes:1073741824}") long storedQuota,
            @Value("${right-hand.previz.files.maximum-stored-objects:8192}") int storedObjects,
            PrevizStoragePolicy policy)
            throws IOException {
        return new PrevizWorkspaceFiles(
                Path.of(root).resolve(".workspace-files"), access, count, quota, storedQuota, storedObjects, policy);
    }

    @Bean
    public PrevizWorkspaceState previzWorkspaceState(
            PrevizWorkspaceMapper mapper,
            PrevizProjectService access,
            PlatformTransactionManager manager,
            @Value("${right-hand.previz.source-root}") String root) {
        return new PrevizWorkspaceState(mapper, access, new TransactionTemplate(manager), Path.of(root));
    }

    @Bean
    public PrevizDocumentStore previzDocumentStore(
            @Value("${right-hand.previz.source-root}") String root,
            PrevizProjectService access,
            PrevizProjectBlobStore blobs,
            PrevizArtifactService artifacts,
            PrevizSourceStore sources,
            PrevizWorkspaceState state,
            @Value("${right-hand.previz.documents.maximum-bytes:16777216}") int maximumBytes,
            @Value("${right-hand.previz.documents.project-quota-bytes:536870912}") long quota,
            @Value("${right-hand.previz.documents.maximum-versions:4096}") int versions,
            PrevizStoragePolicy policy)
            throws IOException {
        return new PrevizDocumentStore(
                Path.of(root).resolve(".documents"),
                access,
                new PrevizDocumentValidator(blobs, artifacts),
                sources,
                state,
                maximumBytes,
                quota,
                versions,
                policy);
    }

    @Bean
    public PrevizProjectBlobStore previzProjectBlobStore(
            @Value("${right-hand.previz.source-root}") String sourceRoot,
            PrevizProjectService access,
            @Value("${right-hand.previz.assets.project-quota-bytes:2147483648}") long quota,
            @Value("${right-hand.previz.assets.minimum-free-bytes:268435456}") long free,
            @Value("${right-hand.previz.assets.maximum-pending-uploads:8}") int pending,
            @Value("${right-hand.previz.assets.maximum-project-assets:4096}") int assets,
            @Value("${right-hand.previz.assets.maximum-upload-records:32768}") int records,
            PrevizStoragePolicy policy)
            throws IOException {
        if (sourceRoot == null || sourceRoot.isBlank() || !Path.of(sourceRoot).isAbsolute())
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.previz.workspace.previz_source_configuration.1"));
        return new PrevizProjectBlobStore(
                Path.of(sourceRoot).resolve(".project-assets"), access, quota, free, pending, assets, records, policy);
    }

    @Bean
    public PrevizSourceStore previzSourceStore(
            @Value("${right-hand.previz.source-root}") String sourceRoot,
            PrevizProjectService access,
            PrevizWorkspaceState state,
            @Value("${right-hand.previz.sources.project-quota-bytes:536870912}") long quota,
            @Value("${right-hand.previz.sources.maximum-versions:4096}") int versions,
            PrevizStoragePolicy policy)
            throws IOException {
        if (sourceRoot == null || sourceRoot.isBlank() || !Path.of(sourceRoot).isAbsolute())
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.previz.workspace.previz_source_configuration.2"));
        return new PrevizSourceStore(Path.of(sourceRoot), access, state, quota, versions, policy);
    }
}
