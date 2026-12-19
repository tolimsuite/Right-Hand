package cn.tolim.righthand.application.core.rps.resolver;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.dto.ReferenceAudioInput;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneFormImage;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormImageService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneService;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class StoryboardImageReferenceResolver {
    private static final Pattern REF_PATTERN = Pattern.compile("@图片(\\d+)\\[([^\\]]+)\\]");

    public static final List<String> DIRECTION_LABELS = List.of("主视", "反打", "左立面", "右立面");

    private static final String DEL_FLAG_NORMAL = "0";

    private static final int IS_USE_YES = 1;

    private static final int IS_SPLIT_SOURCE_NO = 0;

    @Autowired
    private IRightHandRolePropSceneFormImageService rpsFormImageService;

    @Autowired
    private IRightHandRolePropSceneService rpsService;

    @Autowired
    private MediaUrlResolver mediaUrlResolver;

    @Autowired
    private StoryboardPromptAudioReferenceResolver promptAudioReferenceResolver;

    public MediaResolveResult resolveMedia(
            String prompt,
            Long projectId,
            Long episodeId,
            Long userId,
            List<Long> referenceAudioRecordIds,
            List<Long> referenceAudioIds) {
        ResolveResult imageResult = resolve(prompt, projectId, userId);
        StoryboardPromptAudioReferenceResolver.ResolveResult audioResult = promptAudioReferenceResolver.resolve(
                prompt, projectId, episodeId, userId, referenceAudioRecordIds, referenceAudioIds);
        MediaResolveResult result = new MediaResolveResult();
        result.setReferenceImageIds(imageResult.getReferenceImageIds());
        result.setReferenceImageUrls(imageResult.getReferenceImageUrls());
        result.setReferences(imageResult.getReferences());
        result.setUnresolvedNames(imageResult.getUnresolvedNames());
        result.setReferenceAudioUrls(audioResult.getReferenceAudioUrls());
        result.setAudioReferences(audioResult.getAudioReferences());
        result.setUnresolvedAudioNames(audioResult.getUnresolvedAudioNames());
        result.setUnresolvedAudioRecordIds(audioResult.getUnresolvedAudioRecordIds());
        result.setUnresolvedReferenceAudioIds(audioResult.getUnresolvedReferenceAudioIds());
        return result;
    }

    public ResolveResult resolve(String imagePrompt, Long projectId, Long userId) {
        return resolve(imagePrompt, projectId, userId, List.of());
    }

    public ResolveResult resolve(
            String imagePrompt, Long projectId, Long userId, Collection<Long> additionallyEnabledIds) {
        ResolveResult result = new ResolveResult();
        if (StrUtil.isBlank(imagePrompt) || Objects.isNull(projectId) || Objects.isNull(userId)) {
            return result;
        }

        Map<Integer, String> nameByN = new LinkedHashMap<>();
        Matcher m = REF_PATTERN.matcher(imagePrompt);
        while (m.find()) {
            int n;
            try {
                n = Integer.parseInt(m.group(1));
            } catch (NumberFormatException e) {
                continue;
            }
            String name = StrUtil.trimToEmpty(m.group(2));
            if (StrUtil.isBlank(name)) {
                continue;
            }
            nameByN.putIfAbsent(n, name);
        }
        if (nameByN.isEmpty()) {
            return result;
        }

        Set<Long> plannedIds = normalizedIds(additionallyEnabledIds);
        var query = Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                .select(
                        RightHandRolePropSceneFormImage::getId,
                        RightHandRolePropSceneFormImage::getName,
                        RightHandRolePropSceneFormImage::getImageUrl,
                        RightHandRolePropSceneFormImage::getSortOrder)
                .eq(RightHandRolePropSceneFormImage::getProjectId, projectId)
                .eq(RightHandRolePropSceneFormImage::getUserId, userId)
                .eq(RightHandRolePropSceneFormImage::getIsSplitSource, IS_SPLIT_SOURCE_NO)
                .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL);
        if (plannedIds.isEmpty()) {
            query.eq(RightHandRolePropSceneFormImage::getIsUse, IS_USE_YES);
        } else {
            query.and(w -> w.eq(RightHandRolePropSceneFormImage::getIsUse, IS_USE_YES)
                    .or()
                    .in(RightHandRolePropSceneFormImage::getId, plannedIds));
        }
        query.orderByAsc(RightHandRolePropSceneFormImage::getSortOrder)
                .orderByAsc(RightHandRolePropSceneFormImage::getId);
        List<RightHandRolePropSceneFormImage> imgs = rpsFormImageService.list(query);

        Map<String, RightHandRolePropSceneFormImage> byName = new LinkedHashMap<>();
        if (CollectionUtil.isNotEmpty(imgs)) {
            for (RightHandRolePropSceneFormImage img : imgs) {
                if (StrUtil.isBlank(img.getImageUrl())) {
                    continue;
                }
                byName.putIfAbsent(normalizeAssetRefName(img.getName()), img);
            }
        }

        List<Long> ids = new ArrayList<>();
        List<String> urls = new ArrayList<>();
        List<ResolvedRefItem> items = new ArrayList<>();
        List<String> unresolved = new ArrayList<>();
        List<Integer> orderedNs = new ArrayList<>(nameByN.keySet());
        orderedNs.sort(Integer::compareTo);
        for (Integer n : orderedNs) {
            String name = nameByN.get(n);
            RightHandRolePropSceneFormImage hit = lookupByCandidates(byName, name);
            if (Objects.isNull(hit) || StrUtil.isBlank(hit.getImageUrl())) {
                unresolved.add(name);
                continue;
            }
            String fullUrl = mediaUrlResolver.toFullUrl(hit.getImageUrl());
            ids.add(hit.getId());
            urls.add(fullUrl);
            ResolvedRefItem item = new ResolvedRefItem();
            item.setN(n);
            item.setName(name);
            item.setImageId(hit.getId());
            item.setUrl(fullUrl);
            items.add(item);
        }

        result.setReferenceImageIds(ids);
        result.setReferenceImageUrls(urls);
        result.setReferences(items);
        result.setUnresolvedNames(unresolved);
        if (!unresolved.isEmpty()) {
            log.warn(
                    "StoryboardImageReferenceResolver: 部分占位未匹配, projectId={}, userId={}, "
                            + "totalRefs={}, unresolvedCount={}, unresolvedNames={}",
                    projectId,
                    userId,
                    orderedNs.size(),
                    unresolved.size(),
                    unresolved);
        }
        return result;
    }

    public List<ResolvedImageReference> resolveRich(String imagePrompt, Long projectId, Long userId) {
        return resolveRich(imagePrompt, projectId, userId, List.of());
    }

    public List<ResolvedImageReference> resolveRich(
            String imagePrompt, Long projectId, Long userId, Collection<Long> additionallyEnabledIds) {
        List<ResolvedImageReference> out = new ArrayList<>();
        if (StrUtil.isBlank(imagePrompt) || Objects.isNull(projectId) || Objects.isNull(userId)) {
            return out;
        }

        Map<Integer, String> nameByN = new LinkedHashMap<>();
        Matcher m = REF_PATTERN.matcher(imagePrompt);
        while (m.find()) {
            int n;
            try {
                n = Integer.parseInt(m.group(1));
            } catch (NumberFormatException e) {
                continue;
            }
            String name = StrUtil.trimToEmpty(m.group(2));
            if (StrUtil.isBlank(name)) {
                continue;
            }
            nameByN.putIfAbsent(n, name);
        }
        if (nameByN.isEmpty()) {
            return out;
        }

        Set<Long> plannedIds = normalizedIds(additionallyEnabledIds);
        var query = Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                .select(
                        RightHandRolePropSceneFormImage::getId,
                        RightHandRolePropSceneFormImage::getName,
                        RightHandRolePropSceneFormImage::getImageUrl,
                        RightHandRolePropSceneFormImage::getAssetId,
                        RightHandRolePropSceneFormImage::getSortOrder)
                .eq(RightHandRolePropSceneFormImage::getProjectId, projectId)
                .eq(RightHandRolePropSceneFormImage::getUserId, userId)
                .eq(RightHandRolePropSceneFormImage::getIsSplitSource, IS_SPLIT_SOURCE_NO)
                .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL);
        if (plannedIds.isEmpty()) {
            query.eq(RightHandRolePropSceneFormImage::getIsUse, IS_USE_YES);
        } else {
            query.and(w -> w.eq(RightHandRolePropSceneFormImage::getIsUse, IS_USE_YES)
                    .or()
                    .in(RightHandRolePropSceneFormImage::getId, plannedIds));
        }
        query.orderByAsc(RightHandRolePropSceneFormImage::getSortOrder)
                .orderByAsc(RightHandRolePropSceneFormImage::getId);
        List<RightHandRolePropSceneFormImage> imgs = rpsFormImageService.list(query);

        Map<String, RightHandRolePropSceneFormImage> byName = new LinkedHashMap<>();
        Set<Long> assetIds = new HashSet<>();
        if (CollectionUtil.isNotEmpty(imgs)) {
            for (RightHandRolePropSceneFormImage img : imgs) {
                if (StrUtil.isBlank(img.getImageUrl())) {
                    continue;
                }
                RightHandRolePropSceneFormImage prev = byName.putIfAbsent(normalizeAssetRefName(img.getName()), img);
                if (Objects.isNull(prev) && Objects.nonNull(img.getAssetId())) {
                    assetIds.add(img.getAssetId());
                }
            }
        }

        Map<Long, RightHandRolePropScene> assetById = new LinkedHashMap<>();
        if (CollectionUtil.isNotEmpty(assetIds)) {
            List<RightHandRolePropScene> assets = rpsService.list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                    .select(
                            RightHandRolePropScene::getId,
                            RightHandRolePropScene::getName,
                            RightHandRolePropScene::getAssetType)
                    .in(RightHandRolePropScene::getId, assetIds)
                    .eq(RightHandRolePropScene::getProjectId, projectId)
                    .eq(RightHandRolePropScene::getUserId, userId)
                    .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL));
            for (RightHandRolePropScene a : assets) {
                assetById.put(a.getId(), a);
            }
        }

        List<Integer> orderedNs = new ArrayList<>(nameByN.keySet());
        orderedNs.sort(Integer::compareTo);
        for (Integer n : orderedNs) {
            String name = nameByN.get(n);
            ResolvedImageReference ref = new ResolvedImageReference();
            ref.setN(n);
            ref.setName(name);
            RightHandRolePropSceneFormImage hit = lookupByCandidates(byName, name);
            if (Objects.nonNull(hit) && StrUtil.isNotBlank(hit.getImageUrl())) {
                ref.setType(RefType.REFERENCE);
                ref.setImageId(hit.getId());
                ref.setUrl(mediaUrlResolver.toFullUrl(hit.getImageUrl()));
                RightHandRolePropScene asset =
                        Objects.nonNull(hit.getAssetId()) ? assetById.get(hit.getAssetId()) : null;
                if (Objects.nonNull(asset)) {
                    ref.setAssetKind(asset.getAssetType());
                    ref.setAssetName(asset.getName());
                }
            } else {
                ref.setType(RefType.DESCRIPTION);
                log.warn(
                        "StoryboardImageReferenceResolver.resolveRich: 引用未命中可用图(描述化), projectId={}, " + "n={}, name={}",
                        projectId,
                        n,
                        name);
            }
            out.add(ref);
        }
        return out;
    }

    private static Set<Long> normalizedIds(Collection<Long> ids) {
        if (CollectionUtil.isEmpty(ids)) {
            return Collections.emptySet();
        }
        return ids.stream()
                .filter(Objects::nonNull)
                .collect(java.util.stream.Collectors.toCollection(java.util.LinkedHashSet::new));
    }

    public static String normalizeAssetRefName(String s) {
        if (s == null) {
            return "";
        }
        String t = StrUtil.trim(s);
        return t.replace('-', '_').replace('－', '_').replace('‐', '_').replace('–', '_');
    }

    public static List<String> candidateLookupKeys(String rawName) {
        List<String> keys = new ArrayList<>();
        String exact = normalizeAssetRefName(rawName);
        if (StrUtil.isBlank(exact)) {
            return keys;
        }
        keys.add(exact);
        String label = directionLabelOf(exact);
        if (label != null) {
            String base = exact.substring(0, exact.length() - label.length() - 1);
            if (StrUtil.isNotBlank(base)) {
                keys.add(base);
            }
        } else {
            for (String l : DIRECTION_LABELS) {
                keys.add(exact + "_" + l);
            }
        }
        return keys;
    }

    private static String directionLabelOf(String normalizedName) {
        for (String label : DIRECTION_LABELS) {
            if (normalizedName.endsWith("_" + label)) {
                return label;
            }
        }
        return null;
    }

    private static RightHandRolePropSceneFormImage lookupByCandidates(
            Map<String, RightHandRolePropSceneFormImage> byName, String rawName) {
        for (String key : candidateLookupKeys(rawName)) {
            RightHandRolePropSceneFormImage hit = byName.get(key);
            if (Objects.nonNull(hit)) {
                return hit;
            }
        }
        return null;
    }

    public enum RefType {
        REFERENCE,
        DESCRIPTION
    }

    @Data
    public static class ResolvedImageReference {
        private Long imageId;

        private int n;
        private String name;
        private String assetKind;
        private String assetName;
        private String url;
        private RefType type;
    }

    @Data
    public static class ResolvedRefItem {
        private int n;

        private String name;

        private Long imageId;

        private String url;
    }

    @Data
    public static class ResolveResult {
        private List<Long> referenceImageIds = Collections.emptyList();

        private List<String> referenceImageUrls = Collections.emptyList();

        private List<ResolvedRefItem> references = Collections.emptyList();

        private List<String> unresolvedNames = Collections.emptyList();
    }

    @Data
    public static class MediaResolveResult {
        private List<Long> referenceImageIds = Collections.emptyList();
        private List<String> referenceImageUrls = Collections.emptyList();
        private List<ResolvedRefItem> references = Collections.emptyList();
        private List<String> unresolvedNames = Collections.emptyList();
        private List<String> referenceAudioUrls = Collections.emptyList();
        private List<ReferenceAudioInput> audioReferences = Collections.emptyList();
        private List<String> unresolvedAudioNames = Collections.emptyList();
        private List<Long> unresolvedAudioRecordIds = Collections.emptyList();
        private List<Long> unresolvedReferenceAudioIds = Collections.emptyList();
    }
}
