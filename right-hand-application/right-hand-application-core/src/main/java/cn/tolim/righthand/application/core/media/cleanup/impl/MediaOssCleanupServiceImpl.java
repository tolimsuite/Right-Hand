package cn.tolim.righthand.application.core.media.cleanup.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.cleanup.IAdditionalMediaReferenceProvider;
import cn.tolim.righthand.application.core.media.cleanup.IMediaOssCleanupService;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiVoiceLibrary;
import cn.tolim.righthand.application.core.platform.domain.RightHandAudioRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicAsset;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandEpisodeEditor;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneFormImage;
import cn.tolim.righthand.application.core.platform.domain.RightHandRoleVoiceBinding;
import cn.tolim.righthand.application.core.platform.domain.RightHandUserComicAsset;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiVoiceLibraryService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAudioRecordService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicAssetService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandEpisodeEditorService;
import cn.tolim.righthand.application.core.platform.service.IRightHandGenRecordService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormImageService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRoleVoiceBindingService;
import cn.tolim.righthand.application.core.platform.service.IRightHandUserComicAssetService;
import cn.tolim.righthand.communal.integration.oss.core.OssTemplate;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Slf4j
@Service
public class MediaOssCleanupServiceImpl implements IMediaOssCleanupService {
    private static final String DEL_FLAG_NORMAL = "0";
    private static final int REFERENCE_QUERY_BATCH_SIZE = 500;

    @Autowired
    private OssTemplate ossTemplate;

    @Autowired
    private cn.tolim.righthand.application.core.media.provider.impl.MediaTaskFileRegistry mediaTaskFileRegistry;

    @Autowired
    private ThreadPoolTaskExecutor threadPoolTaskExecutor;

    @Autowired
    private IRightHandUserComicAssetService rightHandUserComicAssetService;

    @Autowired
    private IRightHandComicAssetService rightHandComicAssetService;

    @Autowired
    private IRightHandAiVoiceLibraryService rightHandAiVoiceLibraryService;

    @Autowired
    private IRightHandGenRecordService rightHandGenRecordService;

    @Autowired
    private IRightHandComicProjectService rightHandComicProjectService;

    @Autowired
    private IRightHandEpisodeEditorService rightHandEpisodeEditorService;

    @Autowired
    private IRightHandAudioRecordService rightHandAudioRecordService;

    @Autowired
    private MediaUrlResolver mediaUrlResolver;

    @Autowired
    private IRightHandRolePropSceneFormImageService formImageService;

    @Autowired
    private IRightHandRoleVoiceBindingService roleVoiceBindingService;

    @Autowired(required = false)
    private List<IAdditionalMediaReferenceProvider> additionalReferenceProviders = List.of();

    @Override
    public void cleanupFiles(Collection<String> fileUrls) {
        if (Objects.isNull(fileUrls) || fileUrls.isEmpty()) {
            return;
        }
        Set<String> targets = new LinkedHashSet<>();
        for (String url : fileUrls) {
            if (StrUtil.isNotBlank(url)) {
                targets.add(url.trim());
            }
        }
        if (targets.isEmpty()) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    submitCleanup(targets);
                }
            });
            return;
        }
        submitCleanup(targets);
    }

    @Override
    public boolean cleanupFilesNow(Collection<String> fileUrls) {
        return !cleanupFilesNowByFile(fileUrls).containsValue(Boolean.FALSE);
    }

    @Override
    public Map<String, Boolean> cleanupFilesNowByFile(Collection<String> fileUrls) {
        Set<String> targets = normalizeTargets(fileUrls);
        Map<String, Boolean> results = new LinkedHashMap<>();
        Set<String> referencedTargets;
        try {
            referencedTargets = findStillReferencedTargets(targets);
        } catch (Exception e) {
            targets.forEach(url -> results.put(url, Boolean.FALSE));
            log.error("媒体文件引用检查失败，保留全部数据库墓碑: count={}", targets.size(), e);
            return results;
        }
        for (String url : targets) {
            try {
                if (referencedTargets.contains(url)) {
                    log.info("文件仍被业务数据引用，保留对象存储文件, url={}", url);
                    results.put(url, Boolean.TRUE);
                    continue;
                }
                if (!ossTemplate.deleteByUrl(url)) {
                    results.put(url, Boolean.FALSE);
                    log.error("文件删除失败，保留数据库墓碑待重试, url={}", url);
                } else {
                    results.put(url, Boolean.TRUE);
                }
            } catch (Exception e) {
                results.put(url, Boolean.FALSE);
                log.error("文件删除异常，保留数据库墓碑待重试, url={}", url, e);
            }
        }
        return results;
    }

    private void submitCleanup(Set<String> targets) {
        try {
            threadPoolTaskExecutor.execute(() -> doCleanup(targets));
        } catch (Exception rejectEx) {
            log.warn("文件清理提交线程池被拒绝，降级同步执行, count={}", targets.size(), rejectEx);
            doCleanup(targets);
        }
    }

    private void doCleanup(Set<String> targets) {
        Set<String> referencedTargets;
        try {
            referencedTargets = findStillReferencedTargets(targets);
        } catch (Exception e) {
            log.error("媒体文件引用检查失败，本批次跳过物理删除: count={}", targets.size(), e);
            return;
        }
        for (String url : targets) {
            try {
                if (referencedTargets.contains(url)) {
                    log.warn("文件仍被业务数据引用，跳过删除, url={}", url);
                    continue;
                }
                boolean ok = ossTemplate.deleteByUrl(url);
                if (!ok) {
                    String where = ossTemplate.isLocalFile(url) ? "本地" : "远程OSS/COS";
                    log.error("{}文件删除失败（不影响业务，请关注残留文件）, url={}", where, url);
                }
            } catch (Exception e) {
                log.error("文件删除异常（不影响业务，请关注残留文件）, url={}", url, e);
            }
        }
    }

    private Set<String> findStillReferencedTargets(Collection<String> targets) {
        Set<String> normalizedTargets = normalizeTargets(targets);
        Set<String> protectedOriginals = mediaTaskFileRegistry.protectedOriginals(normalizedTargets);
        if (normalizedTargets.size() == 1) {
            String target = normalizedTargets.iterator().next();
            return protectedOriginals.contains(target) || isStillReferenced(target) ? Set.of(target) : Set.of();
        }
        Map<String, Set<String>> candidatesByTarget = new LinkedHashMap<>();
        Set<String> allCandidates = new LinkedHashSet<>();
        for (String target : normalizedTargets) {
            Set<String> candidates = buildCandidates(target);
            candidatesByTarget.put(target, candidates);
            allCandidates.addAll(candidates);
        }
        Set<String> referencedCandidates = loadReferencedCandidates(allCandidates);
        Set<String> referencedTargets = new LinkedHashSet<>();
        referencedTargets.addAll(protectedOriginals);
        for (Map.Entry<String, Set<String>> entry : candidatesByTarget.entrySet()) {
            if (entry.getValue().stream().anyMatch(referencedCandidates::contains)) {
                referencedTargets.add(entry.getKey());
            }
        }
        return referencedTargets;
    }

    private boolean isStillReferenced(String target) {
        List<String> candidates = new ArrayList<>(buildCandidates(target));
        if (rightHandGenRecordService.count(Wrappers.<RightHandGenRecord>lambdaQuery()
                        .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL)
                        .in(RightHandGenRecord::getFileUrl, candidates))
                > 0) {
            return true;
        }
        if (rightHandAudioRecordService.count(Wrappers.<RightHandAudioRecord>lambdaQuery()
                        .eq(RightHandAudioRecord::getDelFlag, DEL_FLAG_NORMAL)
                        .and(wrapper -> wrapper.in(RightHandAudioRecord::getAudioUrl, candidates)
                                .or()
                                .in(RightHandAudioRecord::getSyncVideoUrl, candidates)))
                > 0) {
            return true;
        }
        if (rightHandComicProjectService.count(Wrappers.<RightHandComicProject>lambdaQuery()
                        .eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL)
                        .in(RightHandComicProject::getCoverUrl, candidates))
                > 0) {
            return true;
        }
        if (rightHandEpisodeEditorService.count(Wrappers.<RightHandEpisodeEditor>lambdaQuery()
                        .eq(RightHandEpisodeEditor::getDelFlag, DEL_FLAG_NORMAL)
                        .in(RightHandEpisodeEditor::getCoverUrl, candidates))
                > 0) {
            return true;
        }
        if (rightHandUserComicAssetService.count(Wrappers.<RightHandUserComicAsset>lambdaQuery()
                        .in(RightHandUserComicAsset::getImageUrl, candidates))
                > 0) {
            return true;
        }
        if (rightHandComicAssetService.count(Wrappers.<RightHandComicAsset>lambdaQuery()
                        .eq(RightHandComicAsset::getDelFlag, DEL_FLAG_NORMAL)
                        .in(RightHandComicAsset::getImageUrl, candidates))
                > 0) {
            return true;
        }
        if (rightHandAiVoiceLibraryService.count(Wrappers.<RightHandAiVoiceLibrary>lambdaQuery()
                        .eq(RightHandAiVoiceLibrary::getDelFlag, DEL_FLAG_NORMAL)
                        .in(RightHandAiVoiceLibrary::getSampleUrl, candidates))
                > 0) {
            return true;
        }
        if (Objects.nonNull(formImageService)
                && formImageService.count(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                                .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL)
                                .in(RightHandRolePropSceneFormImage::getImageUrl, candidates))
                        > 0) {
            return true;
        }
        if (Objects.nonNull(roleVoiceBindingService)
                && roleVoiceBindingService.count(Wrappers.<RightHandRoleVoiceBinding>lambdaQuery()
                                .eq(RightHandRoleVoiceBinding::getDelFlag, DEL_FLAG_NORMAL)
                                .and(wrapper -> wrapper.in(RightHandRoleVoiceBinding::getAvatarUrl, candidates)
                                        .or()
                                        .in(RightHandRoleVoiceBinding::getSampleUrl, candidates)
                                        .or()
                                        .in(RightHandRoleVoiceBinding::getReferenceAudioUrl, candidates)))
                        > 0) {
            return true;
        }
        for (IAdditionalMediaReferenceProvider provider : additionalReferenceProviders) {
            if (!provider.findReferenced(candidates).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private Set<String> buildCandidates(String url) {
        Set<String> candidates = new LinkedHashSet<>();
        candidates.add(url);
        String relative = mediaUrlResolver.toRelativePath(url);
        if (StrUtil.isNotBlank(relative)) {
            candidates.add(relative.trim());
        }
        String full = mediaUrlResolver.toFullUrl(url);
        if (StrUtil.isNotBlank(full)) {
            candidates.add(full.trim());
        }
        addUriPathCandidate(candidates, url);
        addUriPathCandidate(candidates, full);
        candidates.removeIf(candidate -> StrUtil.isBlank(candidate) || candidate.length() < 2);
        return candidates;
    }

    private Set<String> loadReferencedCandidates(Set<String> allCandidates) {
        Set<String> referenced = new LinkedHashSet<>();
        List<String> values = new ArrayList<>(allCandidates);
        for (int start = 0; start < values.size(); start += REFERENCE_QUERY_BATCH_SIZE) {
            List<String> batch = values.subList(start, Math.min(start + REFERENCE_QUERY_BATCH_SIZE, values.size()));
            collectReferencedBatch(batch, referenced);
        }
        return referenced;
    }

    private void collectReferencedBatch(List<String> candidates, Set<String> referenced) {
        List<RightHandGenRecord> genRecords = rightHandGenRecordService.list(Wrappers.<RightHandGenRecord>lambdaQuery()
                .select(RightHandGenRecord::getFileUrl)
                .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL)
                .in(RightHandGenRecord::getFileUrl, candidates));
        genRecords.forEach(row -> addReferenced(referenced, row.getFileUrl()));

        List<RightHandAudioRecord> audioRecords =
                rightHandAudioRecordService.list(Wrappers.<RightHandAudioRecord>lambdaQuery()
                        .select(RightHandAudioRecord::getAudioUrl, RightHandAudioRecord::getSyncVideoUrl)
                        .eq(RightHandAudioRecord::getDelFlag, DEL_FLAG_NORMAL)
                        .and(wrapper -> wrapper.in(RightHandAudioRecord::getAudioUrl, candidates)
                                .or()
                                .in(RightHandAudioRecord::getSyncVideoUrl, candidates)));
        audioRecords.forEach(row -> {
            addReferenced(referenced, row.getAudioUrl());
            addReferenced(referenced, row.getSyncVideoUrl());
        });

        List<RightHandComicProject> projects =
                rightHandComicProjectService.list(Wrappers.<RightHandComicProject>lambdaQuery()
                        .select(RightHandComicProject::getCoverUrl)
                        .eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL)
                        .in(RightHandComicProject::getCoverUrl, candidates));
        projects.forEach(row -> addReferenced(referenced, row.getCoverUrl()));

        List<RightHandEpisodeEditor> editors =
                rightHandEpisodeEditorService.list(Wrappers.<RightHandEpisodeEditor>lambdaQuery()
                        .select(RightHandEpisodeEditor::getCoverUrl)
                        .eq(RightHandEpisodeEditor::getDelFlag, DEL_FLAG_NORMAL)
                        .in(RightHandEpisodeEditor::getCoverUrl, candidates));
        editors.forEach(row -> addReferenced(referenced, row.getCoverUrl()));

        List<RightHandUserComicAsset> userAssets =
                rightHandUserComicAssetService.list(Wrappers.<RightHandUserComicAsset>lambdaQuery()
                        .select(RightHandUserComicAsset::getImageUrl)
                        .in(RightHandUserComicAsset::getImageUrl, candidates));
        userAssets.forEach(row -> addReferenced(referenced, row.getImageUrl()));

        List<RightHandComicAsset> officialAssets =
                rightHandComicAssetService.list(Wrappers.<RightHandComicAsset>lambdaQuery()
                        .select(RightHandComicAsset::getImageUrl)
                        .eq(RightHandComicAsset::getDelFlag, DEL_FLAG_NORMAL)
                        .in(RightHandComicAsset::getImageUrl, candidates));
        officialAssets.forEach(row -> addReferenced(referenced, row.getImageUrl()));

        List<RightHandAiVoiceLibrary> voices =
                rightHandAiVoiceLibraryService.list(Wrappers.<RightHandAiVoiceLibrary>lambdaQuery()
                        .select(RightHandAiVoiceLibrary::getSampleUrl)
                        .eq(RightHandAiVoiceLibrary::getDelFlag, DEL_FLAG_NORMAL)
                        .in(RightHandAiVoiceLibrary::getSampleUrl, candidates));
        voices.forEach(row -> addReferenced(referenced, row.getSampleUrl()));

        if (Objects.nonNull(formImageService)) {
            List<RightHandRolePropSceneFormImage> formImages =
                    formImageService.list(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                            .select(RightHandRolePropSceneFormImage::getImageUrl)
                            .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL)
                            .in(RightHandRolePropSceneFormImage::getImageUrl, candidates));
            formImages.forEach(row -> addReferenced(referenced, row.getImageUrl()));
        }

        if (Objects.nonNull(roleVoiceBindingService)) {
            List<RightHandRoleVoiceBinding> bindings =
                    roleVoiceBindingService.list(Wrappers.<RightHandRoleVoiceBinding>lambdaQuery()
                            .select(
                                    RightHandRoleVoiceBinding::getAvatarUrl,
                                    RightHandRoleVoiceBinding::getSampleUrl,
                                    RightHandRoleVoiceBinding::getReferenceAudioUrl)
                            .eq(RightHandRoleVoiceBinding::getDelFlag, DEL_FLAG_NORMAL)
                            .and(wrapper -> wrapper.in(RightHandRoleVoiceBinding::getAvatarUrl, candidates)
                                    .or()
                                    .in(RightHandRoleVoiceBinding::getSampleUrl, candidates)
                                    .or()
                                    .in(RightHandRoleVoiceBinding::getReferenceAudioUrl, candidates)));
            bindings.forEach(row -> {
                addReferenced(referenced, row.getAvatarUrl());
                addReferenced(referenced, row.getSampleUrl());
                addReferenced(referenced, row.getReferenceAudioUrl());
            });
        }
        for (IAdditionalMediaReferenceProvider provider : additionalReferenceProviders) {
            referenced.addAll(provider.findReferenced(candidates));
        }
    }

    private void addReferenced(Set<String> referenced, String value) {
        if (StrUtil.isNotBlank(value)) {
            referenced.add(value.trim());
        }
    }

    private Set<String> normalizeTargets(Collection<String> fileUrls) {
        Set<String> targets = new LinkedHashSet<>();
        if (Objects.isNull(fileUrls)) {
            return targets;
        }
        for (String url : fileUrls) {
            if (StrUtil.isNotBlank(url)) {
                targets.add(url.trim());
            }
        }
        return targets;
    }

    private void addUriPathCandidate(Set<String> candidates, String value) {
        if (StrUtil.isBlank(value)) {
            return;
        }
        try {
            URI uri = URI.create(value.trim());
            String path = uri.getPath();
            if (StrUtil.isNotBlank(path)) {
                candidates.add(path);
                candidates.add(path.startsWith("/") ? path.substring(1) : "/" + path);
            }
        } catch (IllegalArgumentException ignored) {
            log.debug("媒体地址不是标准URI，按原值继续引用探测: value={}", value);
        }
    }
}
