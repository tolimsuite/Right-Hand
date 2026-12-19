package cn.tolim.righthand.application.core.rps.assembler;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.convert.Convert;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneFormImage;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormImageService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneService;
import cn.tolim.righthand.application.core.rps.model.StoryboardSceneContext;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardImageReferenceResolver;
import cn.tolim.righthand.communal.utils.AssetNameNormalizer;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class StoryboardSceneContextAssembler {
    private static final String DEL_FLAG_NORMAL = "0";
    private static final String ASSET_TYPE_SCENE = "scene";
    private static final String SCENE_NAME_KEY = "场景名称";
    private static final String REFERENCE_INFO_KEY = "引用信息";
    private static final List<String> REFERENCE_SECTIONS = List.of("场景", "角色", "道具", "视频", "音频");
    private static final List<String> VIEW_LABELS = List.of("主视", "反打", "左立面", "右立面");
    private static final Pattern REFERENCE_SECTION_PATTERN = Pattern.compile("(场景|角色|道具|视频|音频)\\s*[:：]");
    private static final Pattern BRACKET_NAME_PATTERN = Pattern.compile("\\[([^\\]]+)]");
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Autowired
    private IRightHandRolePropSceneService rolePropSceneService;

    @Autowired
    private IRightHandRolePropSceneFormImageService formImageService;

    public Map<Long, StoryboardSceneContext> assemble(
            List<RightHandStoryboard> storyboards, Long projectId, Long userId) {
        if (CollectionUtil.isEmpty(storyboards) || projectId == null || userId == null) {
            return Map.of();
        }

        Map<Long, Map<String, Object>> paramsByStoryboard = new LinkedHashMap<>();
        Map<Long, String> snapshotNameByStoryboard = new LinkedHashMap<>();
        Set<String> snapshotNameKeys = new LinkedHashSet<>();
        Set<Long> sourceSceneIds = new LinkedHashSet<>();
        for (RightHandStoryboard storyboard : storyboards) {
            Map<String, Object> params = parseScriptParams(storyboard.getScriptParams());
            paramsByStoryboard.put(storyboard.getId(), params);
            String snapshotName = StrUtil.trim(Convert.toStr(params.get(SCENE_NAME_KEY), ""));
            if (StrUtil.isNotBlank(snapshotName)) {
                snapshotNameByStoryboard.put(storyboard.getId(), snapshotName);
                snapshotNameKeys.add(AssetNameNormalizer.normalize(snapshotName));
            }
            if (storyboard.getSourceSceneId() != null) {
                sourceSceneIds.add(storyboard.getSourceSceneId());
            }
        }

        Map<String, RightHandRolePropScene> sceneByNameKey = loadScenesByName(
                projectId, userId, snapshotNameKeys, new LinkedHashSet<>(snapshotNameByStoryboard.values()));
        Map<Long, RightHandRolePropScene> activeSceneById = loadScenesById(projectId, userId, sourceSceneIds);

        Map<Long, RightHandRolePropScene> sceneByStoryboard = new LinkedHashMap<>();
        Set<Long> resolvedSceneIds = new LinkedHashSet<>();
        for (RightHandStoryboard storyboard : storyboards) {
            String snapshotName = snapshotNameByStoryboard.get(storyboard.getId());
            RightHandRolePropScene scene =
                    storyboard.getSourceSceneId() == null ? null : activeSceneById.get(storyboard.getSourceSceneId());
            if (scene == null && StrUtil.isNotBlank(snapshotName)) {
                scene = sceneByNameKey.get(AssetNameNormalizer.normalize(snapshotName));
                if (scene == null) {
                    log.warn(
                            "event=storyboard_scene_context_unresolved reason=scene_name_not_found "
                                    + "projectId={} userId={} storyboardId={} sourceSceneId={} sceneName={}",
                            projectId,
                            userId,
                            storyboard.getId(),
                            storyboard.getSourceSceneId(),
                            snapshotName);
                }
            } else if (scene == null) {
                log.warn(
                        "event=storyboard_scene_context_unresolved reason=legacy_scene_missing "
                                + "projectId={} userId={} storyboardId={} sourceSceneId={}",
                        projectId,
                        userId,
                        storyboard.getId(),
                        storyboard.getSourceSceneId());
            }
            if (scene != null) {
                sceneByStoryboard.put(storyboard.getId(), scene);
                resolvedSceneIds.add(scene.getId());
            }
        }

        Map<Long, List<RightHandRolePropSceneFormImage>> imagesByAsset =
                loadSceneImages(projectId, userId, resolvedSceneIds);
        Map<Long, StoryboardSceneContext> result = new LinkedHashMap<>();
        for (RightHandStoryboard storyboard : storyboards) {
            RightHandRolePropScene scene = sceneByStoryboard.get(storyboard.getId());
            String snapshotName = snapshotNameByStoryboard.get(storyboard.getId());
            if (scene == null) {
                result.put(
                        storyboard.getId(),
                        new StoryboardSceneContext(storyboard.getId(), null, snapshotName, null, null));
                continue;
            }
            Map<String, Object> params = paramsByStoryboard.getOrDefault(storyboard.getId(), Map.of());
            List<RightHandRolePropSceneFormImage> images = imagesByAsset.getOrDefault(scene.getId(), List.of());
            RightHandRolePropSceneFormImage selected = selectReferenceImage(params, images);
            String description = StrUtil.blankToDefault(scene.getIntroduction(), scene.getSummary());
            result.put(
                    storyboard.getId(),
                    new StoryboardSceneContext(
                            storyboard.getId(),
                            scene.getId(),
                            scene.getName(),
                            description,
                            selected == null ? null : selected.getName()));
        }
        return result;
    }

    public void applyReferenceInfo(Map<String, Object> params, StoryboardSceneContext context) {
        if (params == null || context == null) {
            return;
        }
        String current = Convert.toStr(params.get(REFERENCE_INFO_KEY), "");
        String merged = replaceSceneReferenceSection(current, context.referenceImageName());
        if (StrUtil.isBlank(merged)) {
            params.remove(REFERENCE_INFO_KEY);
        } else {
            params.put(REFERENCE_INFO_KEY, merged);
        }
    }

    public String formatPromptContext(StoryboardSceneContext context) {
        if (context == null || StrUtil.isBlank(context.sceneName())) {
            return "";
        }
        StringBuilder text = new StringBuilder();
        text.append("场景名称：").append(context.sceneName()).append('\n');
        if (StrUtil.isNotBlank(context.sceneDescription())) {
            text.append("场景描述：").append(context.sceneDescription()).append('\n');
        }
        if (StrUtil.isNotBlank(context.referenceImageName())) {
            text.append("场景参考图：").append(context.referenceImageName()).append('\n');
        } else {
            text.append("场景参考图：无可用图片，仅使用场景文字\n");
        }
        return text.toString();
    }

    private Map<String, RightHandRolePropScene> loadScenesByName(
            Long projectId, Long userId, Set<String> nameKeys, Set<String> displayNames) {
        if (CollectionUtil.isEmpty(nameKeys)) {
            return Map.of();
        }
        List<RightHandRolePropScene> scenes = rolePropSceneService.list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                .select(
                        RightHandRolePropScene::getId,
                        RightHandRolePropScene::getName,
                        RightHandRolePropScene::getNameNormalized,
                        RightHandRolePropScene::getIntroduction,
                        RightHandRolePropScene::getSummary)
                .eq(RightHandRolePropScene::getProjectId, projectId)
                .eq(RightHandRolePropScene::getUserId, userId)
                .eq(RightHandRolePropScene::getAssetType, ASSET_TYPE_SCENE)
                .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL)
                .and(wrapper -> wrapper.in(RightHandRolePropScene::getNameNormalized, nameKeys)
                        .or()
                        .in(RightHandRolePropScene::getName, displayNames)));
        return scenes.stream()
                .filter(scene -> nameKeys.contains(AssetNameNormalizer.normalize(scene.getName())))
                .collect(Collectors.toMap(
                        scene -> AssetNameNormalizer.normalize(scene.getName()),
                        scene -> scene,
                        (left, right) -> left));
    }

    private Map<Long, RightHandRolePropScene> loadScenesById(Long projectId, Long userId, Set<Long> sceneIds) {
        if (CollectionUtil.isEmpty(sceneIds)) {
            return Map.of();
        }
        List<RightHandRolePropScene> scenes = rolePropSceneService.list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                .select(
                        RightHandRolePropScene::getId, RightHandRolePropScene::getName,
                        RightHandRolePropScene::getIntroduction, RightHandRolePropScene::getSummary)
                .eq(RightHandRolePropScene::getProjectId, projectId)
                .eq(RightHandRolePropScene::getUserId, userId)
                .eq(RightHandRolePropScene::getAssetType, ASSET_TYPE_SCENE)
                .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL)
                .in(RightHandRolePropScene::getId, sceneIds));
        return scenes.stream().collect(Collectors.toMap(RightHandRolePropScene::getId, scene -> scene));
    }

    private Map<Long, List<RightHandRolePropSceneFormImage>> loadSceneImages(
            Long projectId, Long userId, Set<Long> sceneIds) {
        if (CollectionUtil.isEmpty(sceneIds)) {
            return Map.of();
        }
        List<RightHandRolePropSceneFormImage> images =
                formImageService.list(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                        .select(
                                RightHandRolePropSceneFormImage::getId,
                                RightHandRolePropSceneFormImage::getAssetId,
                                RightHandRolePropSceneFormImage::getName,
                                RightHandRolePropSceneFormImage::getImageUrl,
                                RightHandRolePropSceneFormImage::getSortOrder,
                                RightHandRolePropSceneFormImage::getIsSplitSource,
                                RightHandRolePropSceneFormImage::getIsSplitChild)
                        .eq(RightHandRolePropSceneFormImage::getProjectId, projectId)
                        .eq(RightHandRolePropSceneFormImage::getUserId, userId)
                        .eq(RightHandRolePropSceneFormImage::getIsUse, 1)
                        .eq(RightHandRolePropSceneFormImage::getIsSplitSource, 0)
                        .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL)
                        .isNotNull(RightHandRolePropSceneFormImage::getImageUrl)
                        .in(RightHandRolePropSceneFormImage::getAssetId, sceneIds)
                        .orderByAsc(RightHandRolePropSceneFormImage::getSortOrder)
                        .orderByAsc(RightHandRolePropSceneFormImage::getId));
        return images.stream()
                .filter(image -> StrUtil.isNotBlank(image.getName()) && StrUtil.isNotBlank(image.getImageUrl()))
                .collect(Collectors.groupingBy(
                        RightHandRolePropSceneFormImage::getAssetId, LinkedHashMap::new, Collectors.toList()));
    }

    private RightHandRolePropSceneFormImage selectReferenceImage(
            Map<String, Object> params, List<RightHandRolePropSceneFormImage> images) {
        if (CollectionUtil.isEmpty(images)) {
            return null;
        }
        List<String> requestedNames =
                extractBracketNames(extractReferenceSection(Convert.toStr(params.get(REFERENCE_INFO_KEY), ""), "场景"));
        for (String requestedName : requestedNames) {
            RightHandRolePropSceneFormImage exact = findMatchingImage(requestedName, images);
            if (exact != null) {
                return exact;
            }
        }

        List<RightHandRolePropSceneFormImage> splitChildren = images.stream()
                .filter(image -> Objects.equals(image.getIsSplitChild(), 1))
                .sorted(imageComparator())
                .collect(Collectors.toList());
        if (CollectionUtil.isNotEmpty(splitChildren)) {
            String desiredView = inferView(params);
            RightHandRolePropSceneFormImage desired = findViewImage(splitChildren, desiredView);
            if (desired != null) {
                return desired;
            }
            RightHandRolePropSceneFormImage main = findViewImage(splitChildren, VIEW_LABELS.get(0));
            return main == null ? splitChildren.get(0) : main;
        }

        return images.stream()
                .filter(image -> !Objects.equals(image.getIsSplitChild(), 1))
                .sorted(imageComparator())
                .findFirst()
                .orElse(null);
    }

    private Comparator<RightHandRolePropSceneFormImage> imageComparator() {
        return Comparator.comparing(
                        RightHandRolePropSceneFormImage::getSortOrder, Comparator.nullsLast(Integer::compareTo))
                .thenComparing(RightHandRolePropSceneFormImage::getId, Comparator.nullsLast(Long::compareTo));
    }

    private RightHandRolePropSceneFormImage findMatchingImage(
            String requestedName, List<RightHandRolePropSceneFormImage> images) {
        List<String> requestedKeys = StoryboardImageReferenceResolver.candidateLookupKeys(requestedName);
        for (String requestedKey : requestedKeys) {
            for (RightHandRolePropSceneFormImage image : images) {
                String imageKey = StoryboardImageReferenceResolver.normalizeAssetRefName(image.getName());
                if (requestedKey.equals(imageKey)) {
                    return image;
                }
            }
        }
        return null;
    }

    private RightHandRolePropSceneFormImage findViewImage(List<RightHandRolePropSceneFormImage> images, String view) {
        String suffix = "_" + view;
        return images.stream()
                .filter(image -> StrUtil.trimToEmpty(image.getName()).endsWith(suffix))
                .findFirst()
                .orElse(null);
    }

    private String inferView(Map<String, Object> params) {
        StringBuilder text = new StringBuilder();
        for (String key : List.of("拍摄角度", "镜头脚本", "画面说明", "画面描述", "镜头运动", "构图")) {
            text.append(Convert.toStr(params.get(key), "")).append(' ');
        }
        String value = text.toString();
        if (containsAny(value, "反打", "背面", "背后", "后方", "回头", "回望", "转身")) {
            return "反打";
        }
        if (containsAny(value, "左立面", "左侧立面", "向左", "左转", "朝左")) {
            return "左立面";
        }
        if (containsAny(value, "右立面", "右侧立面", "向右", "右转", "朝右")) {
            return "右立面";
        }
        return "主视";
    }

    private boolean containsAny(String value, String... candidates) {
        for (String candidate : candidates) {
            if (value.contains(candidate)) {
                return true;
            }
        }
        return false;
    }

    private Map<String, Object> parseScriptParams(String scriptParams) {
        if (StrUtil.isBlank(scriptParams)) {
            return new LinkedHashMap<>();
        }
        try {
            return OBJECT_MAPPER.readValue(
                    scriptParams,
                    OBJECT_MAPPER.getTypeFactory().constructMapType(LinkedHashMap.class, String.class, Object.class));
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }

    private String replaceSceneReferenceSection(String referenceInfo, String sceneImageName) {
        Map<String, String> sections = parseReferenceSections(referenceInfo);
        if (StrUtil.isNotBlank(sceneImageName)) {
            sections.put("场景", "[" + sceneImageName + "]");
        } else {
            sections.remove("场景");
        }
        List<String> parts = new ArrayList<>();
        for (String label : REFERENCE_SECTIONS) {
            String value = StrUtil.trim(sections.get(label));
            if (StrUtil.isNotBlank(value)) {
                parts.add(label + ":" + value);
            }
        }
        return String.join(" ", parts);
    }

    private Map<String, String> parseReferenceSections(String referenceInfo) {
        Map<String, String> sections = new LinkedHashMap<>();
        if (StrUtil.isBlank(referenceInfo)) {
            return sections;
        }
        Matcher matcher = REFERENCE_SECTION_PATTERN.matcher(referenceInfo);
        List<SectionPosition> positions = new ArrayList<>();
        while (matcher.find()) {
            positions.add(new SectionPosition(matcher.group(1), matcher.end(), matcher.start()));
        }
        for (int i = 0; i < positions.size(); i++) {
            SectionPosition current = positions.get(i);
            int end = i + 1 < positions.size() ? positions.get(i + 1).labelStart() : referenceInfo.length();
            sections.putIfAbsent(current.label(), StrUtil.trim(referenceInfo.substring(current.valueStart(), end)));
        }
        return sections;
    }

    private String extractReferenceSection(String referenceInfo, String sectionName) {
        return parseReferenceSections(referenceInfo).getOrDefault(sectionName, "");
    }

    private List<String> extractBracketNames(String section) {
        List<String> names = new ArrayList<>();
        Matcher matcher = BRACKET_NAME_PATTERN.matcher(StrUtil.nullToEmpty(section));
        while (matcher.find()) {
            String name = StrUtil.trim(matcher.group(1));
            if (StrUtil.isNotBlank(name)) {
                names.add(name);
            }
        }
        return names;
    }

    private record SectionPosition(String label, int valueStart, int labelStart) {}
}
