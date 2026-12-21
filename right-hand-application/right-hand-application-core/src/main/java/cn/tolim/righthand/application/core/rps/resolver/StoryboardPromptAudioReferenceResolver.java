package cn.tolim.righthand.application.core.rps.resolver;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.asset.audio.service.impl.PersonalVoiceAssetService;
import cn.tolim.righthand.application.core.media.dto.ReferenceAudioInput;
import cn.tolim.righthand.application.core.media.util.AudioDurationProber;
import cn.tolim.righthand.application.core.media.util.MediaFormatResolver;
import cn.tolim.righthand.application.core.platform.domain.RightHandAudioAsset;
import cn.tolim.righthand.application.core.platform.domain.RightHandAudioRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandReferenceAudio;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.domain.RightHandRoleVoiceBinding;
import cn.tolim.righthand.application.core.platform.service.IRightHandAudioRecordService;
import cn.tolim.righthand.application.core.platform.service.IRightHandReferenceAudioService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRoleVoiceBindingService;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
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
public class StoryboardPromptAudioReferenceResolver {
    private static final Pattern AUDIO_NAME = Pattern.compile("\\[(音频-[^\\]]+)]");
    private static final Pattern QUOTED_AUDIO_NAME = Pattern.compile("[\\\"“](音频-[^\\\"”]+)[\\\"”]");
    private static final String ASSET_TYPE_CHARACTER = "character";
    private static final String STATUS_ENABLED = "0";
    private static final String STATUS_SUCCEEDED = "SUCCEEDED";
    private static final String DEL_FLAG_NORMAL = "0";

    private static final String BACKFILL_OPERATOR = "system";

    private static final long EPISODE_ID_NONE = 0L;

    @Autowired
    private IRightHandRolePropSceneService rolePropSceneService;

    @Autowired
    private IRightHandRoleVoiceBindingService roleVoiceBindingService;

    @Autowired
    private IRightHandAudioRecordService audioRecordService;

    @Autowired
    private IRightHandReferenceAudioService referenceAudioService;

    @Autowired
    private MediaUrlResolver mediaUrlResolver;

    @Autowired
    private PersonalVoiceAssetService personalVoiceAssets;

    public ResolveResult resolve(
            String text,
            Long projectId,
            Long episodeId,
            Long userId,
            List<Long> audioRecordIds,
            List<Long> referenceAudioIds) {
        ResolveResult result = new ResolveResult();
        if (Objects.isNull(projectId) || Objects.isNull(userId)) {
            return result;
        }
        Map<Integer, String> names = parseNames(text, result);
        List<ReferenceAudioInput> references = new ArrayList<>();
        List<String> unresolved = new ArrayList<>();
        List<Long> unresolvedRecordIds = new ArrayList<>();
        List<Long> unresolvedUploadIds = new ArrayList<>();
        if (CollectionUtil.isNotEmpty(names)) {
            resolveVoiceSamples(
                    names, projectId, episodeId, userId, references, unresolved, result.getUnavailablePersonalVoices());
        }
        int nextIndex = names.keySet().stream().max(Integer::compareTo).orElse(0) + 1;
        nextIndex = resolveAudioRecords(
                audioRecordIds, projectId, episodeId, userId, nextIndex, references, unresolvedRecordIds);
        resolveUploadedAudios(
                referenceAudioIds, projectId, episodeId, userId, nextIndex, references, unresolvedUploadIds);
        result.setReferenceAudioUrls(references.stream()
                .map(ReferenceAudioInput::getSampleUrl)
                .filter(StrUtil::isNotBlank)
                .toList());
        result.setAudioReferences(references);
        result.setUnresolvedAudioNames(unresolved);
        result.setUnresolvedAudioRecordIds(unresolvedRecordIds);
        result.setUnresolvedReferenceAudioIds(unresolvedUploadIds);
        return result;
    }

    private Map<Integer, String> parseNames(String text, ResolveResult resolveResult) {
        StoryboardAudioPlaceholders.PlaceholderResult placeholders = StoryboardAudioPlaceholders.parse(text);
        Map<Integer, String> result = new LinkedHashMap<>(placeholders.getNames());
        if (placeholders.isConflicted()) {
            resolveResult.setInvalidAudioIndex(true);
        }
        if (StrUtil.isBlank(text)) {
            return result;
        }
        int nextIndex = placeholders.nextIndex();
        Set<String> seen = new LinkedHashSet<>(result.values());
        Matcher bracketName = AUDIO_NAME.matcher(text);
        while (bracketName.find()) {
            String name = StrUtil.trim(bracketName.group(1));
            if (StrUtil.isNotBlank(name) && seen.add(name)) {
                result.put(nextIndex++, name);
            }
        }
        Matcher quotedName = QUOTED_AUDIO_NAME.matcher(text);
        while (quotedName.find()) {
            String name = StrUtil.trim(quotedName.group(1));
            if (StrUtil.isNotBlank(name) && seen.add(name)) {
                result.put(nextIndex++, name);
            }
        }
        return result;
    }

    private void resolveVoiceSamples(
            Map<Integer, String> names,
            Long projectId,
            Long episodeId,
            Long userId,
            List<ReferenceAudioInput> references,
            List<String> unresolved,
            List<String> unavailablePersonalVoices) {
        List<RightHandRolePropScene> characters =
                rolePropSceneService.list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                        .select(RightHandRolePropScene::getId, RightHandRolePropScene::getName)
                        .eq(RightHandRolePropScene::getProjectId, projectId)
                        .eq(RightHandRolePropScene::getUserId, userId)
                        .eq(RightHandRolePropScene::getAssetType, ASSET_TYPE_CHARACTER)
                        .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL));
        Map<Long, RightHandRoleVoiceBinding> bindings = loadBindings(characters, projectId, episodeId, userId);
        List<Long> personalIds = bindings.values().stream()
                .map(RightHandRoleVoiceBinding::getPersonalAudioAssetId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, RightHandAudioAsset> personal =
                personalIds.isEmpty() ? Map.of() : personalVoiceAssets.findOwned(personalIds, userId);
        List<Map.Entry<Integer, String>> ordered = new ArrayList<>(names.entrySet());
        ordered.sort(Map.Entry.comparingByKey());
        Set<Long> emittedBindingIds = new LinkedHashSet<>();
        for (Map.Entry<Integer, String> entry : ordered) {
            List<RightHandRolePropScene> matches = matchCharacters(entry.getValue(), characters);
            if (matches.size() > 1
                    && matches.stream()
                            .map(role -> bindings.get(role.getId()))
                            .anyMatch(binding -> binding != null && binding.getPersonalAudioAssetId() != null)) {
                unavailablePersonalVoices.add(entry.getValue());
                continue;
            }
            RightHandRolePropScene character = matches.isEmpty() ? null : matches.get(0);
            RightHandRoleVoiceBinding binding = character == null ? null : bindings.get(character.getId());
            if (binding != null && binding.getPersonalAudioAssetId() != null) {
                RightHandAudioAsset recording = personal.get(binding.getPersonalAudioAssetId());
                if (recording == null || StrUtil.isBlank(recording.getAudioUrl())) {
                    unavailablePersonalVoices.add(entry.getValue());
                } else if (emittedBindingIds.add(binding.getId())) {
                    ReferenceAudioInput input = new ReferenceAudioInput();
                    input.setIndex(entry.getKey());
                    input.setName(entry.getValue());
                    input.setSourceType(ReferenceAudioInput.SOURCE_PERSONAL_VOICE);
                    input.setAssetId(character.getId());
                    input.setBindingId(binding.getId());
                    input.setPersonalAudioAssetId(recording.getId());
                    input.setVoiceName(recording.getAssetTitle());
                    input.setSampleUrl(mediaUrlResolver.toFullUrl(recording.getAudioUrl()));
                    input.setFormat(recording.getAudioFormat());
                    input.setDurationMs(recording.getDurationMs());
                    references.add(input);
                }
                continue;
            }
            boolean useUploaded = Objects.nonNull(binding) && StrUtil.isNotBlank(binding.getReferenceAudioUrl());
            String relativeUrl = Objects.isNull(binding)
                    ? null
                    : (useUploaded ? binding.getReferenceAudioUrl() : binding.getSampleUrl());
            if (StrUtil.isBlank(relativeUrl)) {
                if (!unresolved.contains(entry.getValue())) {
                    unresolved.add(entry.getValue());
                }
                continue;
            }
            if (!emittedBindingIds.add(binding.getId())) {
                continue;
            }
            String fullUrl = mediaUrlResolver.toFullUrl(relativeUrl);
            ReferenceAudioInput input = new ReferenceAudioInput();
            input.setIndex(entry.getKey());
            input.setName(entry.getValue());
            input.setSourceType(ReferenceAudioInput.SOURCE_VOICE_SAMPLE);
            input.setAssetId(character.getId());
            input.setBindingId(binding.getId());
            input.setVoiceLibraryId(binding.getVoiceLibraryId());
            input.setVoiceName(binding.getVoiceName());
            input.setSampleUrl(fullUrl);
            input.setFormat(MediaFormatResolver.resolveFormat(fullUrl));
            if (useUploaded) {
                input.setReferenceAudioId(binding.getReferenceAudioId());
                input.setDurationMs(binding.getReferenceAudioDurationMs());
            } else {
                input.setDurationMs(resolveSampleDurationMs(binding, fullUrl));
            }
            references.add(input);
        }
    }

    private Integer resolveSampleDurationMs(RightHandRoleVoiceBinding binding, String fullUrl) {
        Integer durationMs = binding.getSampleDurationMs();
        if (Objects.nonNull(durationMs) && durationMs > 0) {
            return durationMs;
        }
        Integer probed = AudioDurationProber.probeDurationMs(fullUrl);
        backfillSampleDuration(binding.getId(), probed);
        return probed;
    }

    private void backfillSampleDuration(Long bindingId, Integer durationMs) {
        if (Objects.isNull(bindingId) || Objects.isNull(durationMs) || durationMs <= 0) {
            return;
        }
        try {
            RightHandRoleVoiceBinding update = new RightHandRoleVoiceBinding();
            update.setId(bindingId);
            update.setSampleDurationMs(durationMs);
            update.setUpdateTime(DateUtils.getNowDate());
            update.setUpdateBy(BACKFILL_OPERATOR);
            roleVoiceBindingService.updateById(update);
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.rps.resolver.storyboard_prompt_audio_reference_resolver.1",
                    bindingId,
                    ex.getMessage()));
        }
    }

    private Map<Long, RightHandRoleVoiceBinding> loadBindings(
            List<RightHandRolePropScene> characters, Long projectId, Long episodeId, Long userId) {
        if (CollectionUtil.isEmpty(characters)) {
            return Collections.emptyMap();
        }
        List<Long> assetIds =
                characters.stream().map(RightHandRolePropScene::getId).toList();
        List<RightHandRoleVoiceBinding> rows =
                roleVoiceBindingService.list(Wrappers.<RightHandRoleVoiceBinding>lambdaQuery()
                        .select(
                                RightHandRoleVoiceBinding::getId,
                                RightHandRoleVoiceBinding::getAssetId,
                                RightHandRoleVoiceBinding::getEpisodeId,
                                RightHandRoleVoiceBinding::getVoiceLibraryId,
                                RightHandRoleVoiceBinding::getPersonalAudioAssetId,
                                RightHandRoleVoiceBinding::getVoiceName,
                                RightHandRoleVoiceBinding::getSampleUrl,
                                RightHandRoleVoiceBinding::getSampleDurationMs,
                                RightHandRoleVoiceBinding::getReferenceAudioId,
                                RightHandRoleVoiceBinding::getReferenceAudioUrl,
                                RightHandRoleVoiceBinding::getReferenceAudioDurationMs)
                        .in(RightHandRoleVoiceBinding::getAssetId, assetIds)
                        .eq(RightHandRoleVoiceBinding::getProjectId, projectId)
                        .eq(RightHandRoleVoiceBinding::getUserId, userId)
                        .and(
                                Objects.nonNull(episodeId),
                                wrapper -> wrapper.eq(RightHandRoleVoiceBinding::getEpisodeId, episodeId)
                                        .or()
                                        .isNull(RightHandRoleVoiceBinding::getEpisodeId)
                                        .or()
                                        .eq(RightHandRoleVoiceBinding::getEpisodeId, 0L))
                        .eq(RightHandRoleVoiceBinding::getStatus, STATUS_ENABLED)
                        .eq(RightHandRoleVoiceBinding::getDelFlag, DEL_FLAG_NORMAL));
        Map<Long, RightHandRoleVoiceBinding> result = new LinkedHashMap<>();
        for (RightHandRoleVoiceBinding row : rows) {
            RightHandRoleVoiceBinding current = result.get(row.getAssetId());
            boolean exact = Objects.nonNull(episodeId) && Objects.equals(row.getEpisodeId(), episodeId);
            boolean currentExact = Objects.nonNull(current)
                    && Objects.nonNull(episodeId)
                    && Objects.equals(current.getEpisodeId(), episodeId);
            if (Objects.isNull(current) || (exact && !currentExact)) {
                result.put(row.getAssetId(), row);
            }
        }
        return result;
    }

    private List<RightHandRolePropScene> matchCharacters(String audioName, List<RightHandRolePropScene> characters) {
        String normalized = normalizeAudioName(audioName);
        List<RightHandRolePropScene> candidates = characters.stream()
                .filter(character -> {
                    String roleName = normalizeAudioName(character.getName());
                    return StrUtil.isNotBlank(roleName)
                            && (normalized.equals(roleName) || normalized.startsWith(roleName + "_"));
                })
                .sorted(Comparator.comparingInt((RightHandRolePropScene role) ->
                                normalizeAudioName(role.getName()).length())
                        .reversed())
                .toList();
        if (candidates.isEmpty()) return candidates;
        int bestLength = normalizeAudioName(candidates.get(0).getName()).length();
        return candidates.stream()
                .takeWhile(role -> normalizeAudioName(role.getName()).length() == bestLength)
                .toList();
    }

    private int resolveAudioRecords(
            List<Long> audioRecordIds,
            Long projectId,
            Long episodeId,
            Long userId,
            int startIndex,
            List<ReferenceAudioInput> references,
            List<Long> unresolvedRecordIds) {
        if (CollectionUtil.isEmpty(audioRecordIds)) {
            return startIndex;
        }
        List<Long> orderedIds =
                audioRecordIds.stream().filter(Objects::nonNull).distinct().toList();
        if (CollectionUtil.isEmpty(orderedIds)) {
            return startIndex;
        }
        List<RightHandAudioRecord> records = audioRecordService.list(Wrappers.<RightHandAudioRecord>lambdaQuery()
                .select(
                        RightHandAudioRecord::getId, RightHandAudioRecord::getAudioUrl,
                        RightHandAudioRecord::getDurationMs, RightHandAudioRecord::getVoiceLibraryId)
                .in(RightHandAudioRecord::getId, orderedIds)
                .eq(RightHandAudioRecord::getProjectId, projectId)
                .eq(Objects.nonNull(episodeId), RightHandAudioRecord::getEpisodeId, episodeId)
                .eq(RightHandAudioRecord::getUserId, userId)
                .eq(RightHandAudioRecord::getStatus, STATUS_SUCCEEDED)
                .eq(RightHandAudioRecord::getDelFlag, DEL_FLAG_NORMAL));
        Map<Long, RightHandAudioRecord> byId = new LinkedHashMap<>();
        records.forEach(record -> byId.put(record.getId(), record));
        int index = startIndex;
        for (Long id : orderedIds) {
            RightHandAudioRecord record = byId.get(id);
            if (Objects.isNull(record) || StrUtil.isBlank(record.getAudioUrl())) {
                unresolvedRecordIds.add(id);
                continue;
            }
            String fullUrl = mediaUrlResolver.toFullUrl(record.getAudioUrl());
            ReferenceAudioInput input = new ReferenceAudioInput();
            input.setIndex(index++);
            input.setName("音频记录" + id);
            input.setSourceType(ReferenceAudioInput.SOURCE_AUDIO_RECORD);
            input.setAudioRecordId(id);
            input.setVoiceLibraryId(record.getVoiceLibraryId());
            input.setSampleUrl(fullUrl);
            input.setFormat(MediaFormatResolver.resolveFormat(fullUrl));
            Integer durationMs = record.getDurationMs();
            input.setDurationMs(
                    Objects.nonNull(durationMs) && durationMs > 0
                            ? durationMs
                            : AudioDurationProber.probeDurationMs(fullUrl));
            references.add(input);
        }
        return index;
    }

    private void resolveUploadedAudios(
            List<Long> referenceAudioIds,
            Long projectId,
            Long episodeId,
            Long userId,
            int startIndex,
            List<ReferenceAudioInput> references,
            List<Long> unresolvedUploadIds) {
        if (CollectionUtil.isEmpty(referenceAudioIds)) {
            return;
        }
        List<Long> orderedIds =
                referenceAudioIds.stream().filter(Objects::nonNull).distinct().toList();
        if (CollectionUtil.isEmpty(orderedIds)) {
            return;
        }
        List<RightHandReferenceAudio> rows = referenceAudioService.list(Wrappers.<RightHandReferenceAudio>lambdaQuery()
                .select(
                        RightHandReferenceAudio::getId,
                        RightHandReferenceAudio::getAudioName,
                        RightHandReferenceAudio::getAudioUrl,
                        RightHandReferenceAudio::getDurationMs,
                        RightHandReferenceAudio::getAudioFormat)
                .in(RightHandReferenceAudio::getId, orderedIds)
                .eq(RightHandReferenceAudio::getProjectId, projectId)
                .eq(RightHandReferenceAudio::getUserId, userId)
                .and(
                        Objects.nonNull(episodeId),
                        wrapper -> wrapper.eq(RightHandReferenceAudio::getEpisodeId, episodeId)
                                .or()
                                .eq(RightHandReferenceAudio::getEpisodeId, EPISODE_ID_NONE))
                .eq(RightHandReferenceAudio::getStatus, STATUS_ENABLED)
                .eq(RightHandReferenceAudio::getDelFlag, DEL_FLAG_NORMAL));
        Map<Long, RightHandReferenceAudio> byId = new LinkedHashMap<>();
        rows.forEach(row -> byId.put(row.getId(), row));
        int index = startIndex;
        for (Long id : orderedIds) {
            RightHandReferenceAudio audio = byId.get(id);
            if (Objects.isNull(audio) || StrUtil.isBlank(audio.getAudioUrl())) {
                unresolvedUploadIds.add(id);
                continue;
            }
            String fullUrl = mediaUrlResolver.toFullUrl(audio.getAudioUrl());
            ReferenceAudioInput input = new ReferenceAudioInput();
            input.setIndex(index++);
            input.setName(StrUtil.isNotBlank(audio.getAudioName()) ? audio.getAudioName() : "参考音频" + id);
            input.setSourceType(ReferenceAudioInput.SOURCE_UPLOAD);
            input.setReferenceAudioId(id);
            input.setSampleUrl(fullUrl);
            input.setFormat(
                    StrUtil.isNotBlank(audio.getAudioFormat())
                            ? audio.getAudioFormat()
                            : MediaFormatResolver.resolveFormat(fullUrl));
            input.setDurationMs(audio.getDurationMs());
            references.add(input);
        }
    }

    private String normalizeAudioName(String name) {
        String value = StrUtil.removePrefix(StrUtil.trimToEmpty(name), "音频-");
        return value.replace('*', '_')
                .replace('-', '_')
                .replace('－', '_')
                .replace('—', '_')
                .replace('–', '_')
                .toLowerCase(Locale.ROOT);
    }

    @Data
    public static class ResolveResult {
        private List<String> referenceAudioUrls = Collections.emptyList();

        private List<ReferenceAudioInput> audioReferences = Collections.emptyList();

        private List<String> unresolvedAudioNames = Collections.emptyList();

        @JsonIgnore
        private final List<String> unavailablePersonalVoices = new ArrayList<>();

        private List<Long> unresolvedAudioRecordIds = Collections.emptyList();

        private List<Long> unresolvedReferenceAudioIds = Collections.emptyList();

        @JsonIgnore
        private boolean invalidAudioIndex;
    }
}
