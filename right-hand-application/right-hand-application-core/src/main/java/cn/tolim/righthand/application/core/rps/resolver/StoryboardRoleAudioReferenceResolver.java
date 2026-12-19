package cn.tolim.righthand.application.core.rps.resolver;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.asset.audio.service.impl.PersonalVoiceAssetService;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.domain.RightHandRoleVoiceBinding;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRoleVoiceBindingService;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardAudioReferenceResolver.DialogueSegment;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class StoryboardRoleAudioReferenceResolver {
    private static final String ASSET_TYPE_CHARACTER = "character";
    private static final String STATUS_ENABLED = "0";
    private static final String DEL_FLAG_NORMAL = "0";
    private static final String AUDIO_NAME_PREFIX = "音频-";

    private static final Pattern AUDIO_SECTION =
            Pattern.compile("音频\\s*[:：]\\s*.*?(?=(?:场景|角色|道具|视频)\\s*[:：]|$)", Pattern.DOTALL);

    private static final Pattern AUDIO_ROLE_MAPPING_SECTION =
            Pattern.compile("(?m)^[\\t ]*音频角色映射\\s*[:：][^\\r\\n]*(?:\\R|$)");

    private static final Pattern STAGE_DIRECTION_ONLY = Pattern.compile("^(?:\\s*[（(][^（）()]*[）)]\\s*)+[。.!！?？…\\s]*$");

    @Autowired
    private IRightHandRolePropSceneService rolePropSceneService;

    @Autowired
    private IRightHandRoleVoiceBindingService roleVoiceBindingService;

    @Autowired
    private StoryboardAudioReferenceResolver dialogueResolver;

    @Autowired
    private PersonalVoiceAssetService personalVoiceAssets;

    public List<String> loadAvailableReferenceNames(Long projectId, Long episodeId, Long userId) {
        if (Objects.isNull(projectId) || Objects.isNull(userId)) {
            return Collections.emptyList();
        }
        List<RightHandRolePropScene> characters =
                rolePropSceneService.list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                        .select(RightHandRolePropScene::getId, RightHandRolePropScene::getName)
                        .eq(RightHandRolePropScene::getProjectId, projectId)
                        .eq(RightHandRolePropScene::getUserId, userId)
                        .eq(RightHandRolePropScene::getAssetType, ASSET_TYPE_CHARACTER)
                        .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL)
                        .orderByAsc(RightHandRolePropScene::getId));
        return loadAvailableReferenceNames(characters, projectId, episodeId, userId);
    }

    public List<String> loadAvailableReferenceNames(
            List<RightHandRolePropScene> characters, Long projectId, Long episodeId, Long userId) {
        if (CollectionUtil.isEmpty(characters) || Objects.isNull(projectId) || Objects.isNull(userId)) {
            return Collections.emptyList();
        }
        List<Long> assetIds = characters.stream()
                .map(RightHandRolePropScene::getId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (CollectionUtil.isEmpty(assetIds)) {
            return Collections.emptyList();
        }
        List<RightHandRoleVoiceBinding> bindings =
                roleVoiceBindingService.list(Wrappers.<RightHandRoleVoiceBinding>lambdaQuery()
                        .select(
                                RightHandRoleVoiceBinding::getId,
                                RightHandRoleVoiceBinding::getAssetId,
                                RightHandRoleVoiceBinding::getEpisodeId,
                                RightHandRoleVoiceBinding::getPersonalAudioAssetId,
                                RightHandRoleVoiceBinding::getSampleUrl,
                                RightHandRoleVoiceBinding::getReferenceAudioUrl)
                        .in(RightHandRoleVoiceBinding::getAssetId, assetIds)
                        .eq(RightHandRoleVoiceBinding::getProjectId, projectId)
                        .eq(RightHandRoleVoiceBinding::getUserId, userId)
                        .and(wrapper -> {
                            if (Objects.nonNull(episodeId)) {
                                wrapper.eq(RightHandRoleVoiceBinding::getEpisodeId, episodeId)
                                        .or()
                                        .isNull(RightHandRoleVoiceBinding::getEpisodeId)
                                        .or()
                                        .eq(RightHandRoleVoiceBinding::getEpisodeId, 0L);
                            } else {
                                wrapper.isNull(RightHandRoleVoiceBinding::getEpisodeId)
                                        .or()
                                        .eq(RightHandRoleVoiceBinding::getEpisodeId, 0L);
                            }
                        })
                        .eq(RightHandRoleVoiceBinding::getStatus, STATUS_ENABLED)
                        .eq(RightHandRoleVoiceBinding::getDelFlag, DEL_FLAG_NORMAL));
        if (CollectionUtil.isEmpty(bindings)) {
            return Collections.emptyList();
        }
        Map<Long, RightHandRoleVoiceBinding> bindingByAssetId = chooseEffectiveBindings(bindings, episodeId);
        List<Long> personalIds = bindingByAssetId.values().stream()
                .map(RightHandRoleVoiceBinding::getPersonalAudioAssetId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Set<Long> usablePersonalIds = personalIds.isEmpty()
                ? Set.of()
                : personalVoiceAssets.findOwned(personalIds, userId).keySet();
        List<String> result = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (RightHandRolePropScene character : characters) {
            if (Objects.isNull(character)
                    || Objects.isNull(character.getId())
                    || !bindingByAssetId.containsKey(character.getId())
                    || StrUtil.isBlank(character.getName())) {
                continue;
            }
            Long personalId = bindingByAssetId.get(character.getId()).getPersonalAudioAssetId();
            if (personalId != null && !usablePersonalIds.contains(personalId)) continue;
            String referenceName = AUDIO_NAME_PREFIX + character.getName().trim();
            if (seen.add(referenceName)) {
                result.add(referenceName);
            }
        }
        return result;
    }

    public List<String> resolveSpeakerReferenceNames(String dialogueText, List<String> availableReferenceNames) {
        if (CollectionUtil.isEmpty(availableReferenceNames)) {
            return Collections.emptyList();
        }
        List<String> candidates = availableReferenceNames.stream()
                .filter(StrUtil::isNotBlank)
                .filter(name -> name.startsWith(AUDIO_NAME_PREFIX))
                .map(String::trim)
                .distinct()
                .toList();
        if (CollectionUtil.isEmpty(candidates)) {
            return Collections.emptyList();
        }
        List<String> speakerReferences = extractSpeakerReferenceNames(dialogueText);
        List<String> result = new ArrayList<>();
        Set<String> seenRoles = new LinkedHashSet<>();
        for (String speakerReference : speakerReferences) {
            String roleName = StrUtil.removePrefix(speakerReference, AUDIO_NAME_PREFIX);
            String matched = matchAvailableReference(roleName, candidates);
            if (StrUtil.isBlank(matched)) {
                continue;
            }
            String canonical = AUDIO_NAME_PREFIX + roleName.trim();
            String roleKey = normalizeRoleName(canonical);
            if (seenRoles.add(roleKey)) {
                result.add(canonical);
            }
        }
        return result;
    }

    public List<String> extractSpeakerReferenceNames(String dialogueText) {
        if (StrUtil.isBlank(dialogueText)) {
            return Collections.emptyList();
        }
        List<DialogueSegment> segments = dialogueResolver.parse(dialogueText);
        if (CollectionUtil.isEmpty(segments)) {
            return Collections.emptyList();
        }
        List<String> result = new ArrayList<>();
        Set<String> seenRoles = new LinkedHashSet<>();
        for (DialogueSegment segment : segments) {
            String roleName = Objects.isNull(segment) ? null : segment.getRoleName();
            if (StrUtil.isBlank(roleName) || !hasSpokenContent(segment)) {
                continue;
            }
            String canonical = AUDIO_NAME_PREFIX + roleName.trim();
            if (seenRoles.add(normalizeRoleName(canonical))) {
                result.add(canonical);
            }
        }
        return result;
    }

    private static boolean hasSpokenContent(DialogueSegment segment) {
        String text = StrUtil.trimToEmpty(segment.getText());
        if (text.isEmpty()) return false;
        String raw = StrUtil.nullToEmpty(segment.getRawSegment());
        if (raw.indexOf('“') >= 0 || raw.indexOf('"') >= 0 || raw.indexOf('「') >= 0 || raw.indexOf('『') >= 0)
            return true;
        return !Set.of("无", "无台词", "无对白").contains(text)
                && !STAGE_DIRECTION_ONLY.matcher(text).matches();
    }

    public String ensureReferenceInfo(String referenceInfo, String dialogueText, List<String> availableReferenceNames) {
        List<String> speakerReferences = resolveSpeakerReferenceNames(dialogueText, availableReferenceNames);
        if (CollectionUtil.isEmpty(speakerReferences)) {
            return referenceInfo;
        }
        String audioSection = "音频："
                + speakerReferences.stream()
                        .map(name -> "[" + name + "]")
                        .collect(java.util.stream.Collectors.joining("、"));
        String source = StrUtil.nullToEmpty(referenceInfo).strip();
        if (StrUtil.isBlank(source)) {
            return audioSection;
        }
        Matcher matcher = AUDIO_SECTION.matcher(source);
        if (matcher.find()) {
            return matcher.replaceFirst(Matcher.quoteReplacement(audioSection)).strip();
        }
        String separator = source.contains("\n") ? "\n" : "；";
        return source + separator + audioSection;
    }

    public String normalizeGeneratedVideoPrompt(
            String prompt, String dialogueText, List<String> availableReferenceNames) {
        if (StrUtil.isBlank(prompt)) {
            return prompt;
        }
        List<String> speakerReferences = resolveSpeakerReferenceNames(dialogueText, availableReferenceNames);
        return reconcilePromptAudioReferences(prompt, speakerReferences);
    }

    public String alignPromptToResolvedRoleReferences(
            String prompt, String dialogueText, List<String> resolvedRoleReferenceNames) {
        if (StrUtil.isBlank(prompt)) {
            return prompt;
        }
        List<String> speakerReferences = resolveSpeakerReferenceNames(dialogueText, resolvedRoleReferenceNames);
        return reconcilePromptAudioReferences(prompt, speakerReferences);
    }

    public String alignPromptToOrderedRoleReferences(String prompt, List<String> orderedReferenceNames) {
        return StrUtil.isBlank(prompt) ? prompt : reconcilePromptAudioReferences(prompt, orderedReferenceNames);
    }

    public String normalizeStoredVideoPrompt(String prompt, String dialogueText) {
        if (StrUtil.isBlank(prompt)) {
            return prompt;
        }
        List<String> speakerReferences = extractSpeakerReferenceNames(dialogueText);
        if (CollectionUtil.isEmpty(speakerReferences)) {
            return prompt;
        }
        return reconcilePromptAudioReferences(prompt, speakerReferences);
    }

    private String reconcilePromptAudioReferences(String prompt, List<String> speakerReferences) {
        if (hasExactAudioReferences(prompt, speakerReferences)) {
            return prompt;
        }

        String source = AUDIO_ROLE_MAPPING_SECTION.matcher(prompt).replaceAll("");
        Matcher matcher = StoryboardAudioPlaceholders.pattern().matcher(source);
        StringBuffer rewritten = new StringBuffer();
        Set<Integer> placedIndexes = new LinkedHashSet<>();
        while (matcher.find()) {
            String originalName = StrUtil.trimToEmpty(matcher.group(2));
            int expectedIndex = findExpectedReferenceIndex(originalName, speakerReferences);
            String replacement;
            if (expectedIndex >= 0) {
                String canonicalName = speakerReferences.get(expectedIndex);
                replacement = buildAudioPlaceholder(expectedIndex, canonicalName);
                placedIndexes.add(expectedIndex);
            } else {
                replacement = readableAudioName(originalName);
            }
            matcher.appendReplacement(rewritten, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(rewritten);

        String repaired = rewritten.toString().stripTrailing();
        List<String> missingMappings = new ArrayList<>();
        for (int i = 0; i < speakerReferences.size(); i++) {
            if (!placedIndexes.contains(i)) {
                String referenceName = speakerReferences.get(i);
                String roleName = StrUtil.removePrefix(referenceName, AUDIO_NAME_PREFIX);
                missingMappings.add(roleName + "声音参考" + buildAudioPlaceholder(i, referenceName));
            }
        }
        if (CollectionUtil.isEmpty(missingMappings)) {
            return repaired;
        }
        return repaired + "\n音频角色映射：" + String.join("；", missingMappings) + "。";
    }

    private boolean hasExactAudioReferences(String prompt, List<String> speakerReferences) {
        StoryboardAudioPlaceholders.PlaceholderResult placeholders = StoryboardAudioPlaceholders.parse(prompt);
        Map<Integer, String> names = placeholders.getNames();
        if (placeholders.isConflicted() || names.size() != speakerReferences.size()) {
            return false;
        }
        for (int i = 0; i < speakerReferences.size(); i++) {
            if (!Objects.equals(speakerReferences.get(i), StrUtil.trim(names.get(i + 1)))) {
                return false;
            }
        }
        return true;
    }

    private int findExpectedReferenceIndex(String referenceName, List<String> speakerReferences) {
        String normalizedReference = normalizeRoleName(referenceName);
        if (StrUtil.isBlank(normalizedReference)) {
            return -1;
        }
        int legacyMatchIndex = -1;
        int legacyMatchLength = -1;
        for (int i = 0; i < speakerReferences.size(); i++) {
            String normalizedExpected = normalizeRoleName(speakerReferences.get(i));
            if (Objects.equals(normalizedReference, normalizedExpected)) {
                return i;
            }
            if (normalizedReference.startsWith(normalizedExpected + "_")
                    && normalizedExpected.length() > legacyMatchLength) {
                legacyMatchIndex = i;
                legacyMatchLength = normalizedExpected.length();
            }
        }
        return legacyMatchIndex;
    }

    private String buildAudioPlaceholder(int zeroBasedIndex, String referenceName) {
        return "@音频" + (zeroBasedIndex + 1) + "[" + referenceName + "]";
    }

    private String readableAudioName(String referenceName) {
        return StrUtil.removePrefix(StrUtil.trimToEmpty(referenceName), AUDIO_NAME_PREFIX);
    }

    private Map<Long, RightHandRoleVoiceBinding> chooseEffectiveBindings(
            List<RightHandRoleVoiceBinding> bindings, Long episodeId) {
        Map<Long, RightHandRoleVoiceBinding> result = new HashMap<>();
        for (RightHandRoleVoiceBinding candidate : bindings) {
            if (Objects.isNull(candidate)
                    || Objects.isNull(candidate.getAssetId())
                    || (candidate.getPersonalAudioAssetId() == null
                            && StrUtil.isBlank(candidate.getReferenceAudioUrl())
                            && StrUtil.isBlank(candidate.getSampleUrl()))) {
                continue;
            }
            RightHandRoleVoiceBinding existing = result.get(candidate.getAssetId());
            if (Objects.isNull(existing) || shouldPrefer(candidate, existing, episodeId)) {
                result.put(candidate.getAssetId(), candidate);
            }
        }
        return result;
    }

    private boolean shouldPrefer(
            RightHandRoleVoiceBinding candidate, RightHandRoleVoiceBinding existing, Long episodeId) {
        boolean candidateExact = Objects.nonNull(episodeId) && Objects.equals(candidate.getEpisodeId(), episodeId);
        boolean existingExact = Objects.nonNull(episodeId) && Objects.equals(existing.getEpisodeId(), episodeId);
        return candidateExact && !existingExact;
    }

    private String matchAvailableReference(String roleName, List<String> candidates) {
        if (StrUtil.isBlank(roleName)) {
            return null;
        }
        String normalizedRole = normalizeRoleName(roleName);
        Map<String, String> legacyMatches = new LinkedHashMap<>();
        for (String candidate : candidates) {
            String normalizedCandidate = normalizeRoleName(candidate);
            if (Objects.equals(normalizedRole, normalizedCandidate)) {
                return candidate;
            }
            if (normalizedCandidate.startsWith(normalizedRole + "_")) {
                legacyMatches.putIfAbsent(normalizedCandidate, candidate);
            }
        }
        return legacyMatches.values().stream().findFirst().orElse(null);
    }

    private String normalizeRoleName(String name) {
        String value = StrUtil.removePrefix(StrUtil.trimToEmpty(name), AUDIO_NAME_PREFIX);
        return value.replace('*', '_')
                .replace('-', '_')
                .replace('－', '_')
                .replace('—', '_')
                .replace('–', '_')
                .toLowerCase(Locale.ROOT);
    }
}
