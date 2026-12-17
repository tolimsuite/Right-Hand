package com.righthand.asset.service.voice;

import com.righthand.asset.entity.voice.AssetVoiceEntity;
import com.righthand.asset.entity.voice.AssetVoiceTagEntity;
import com.righthand.asset.repository.voice.AssetVoiceRepository;
import com.righthand.asset.repository.voice.AssetVoiceTagRepository;
import com.righthand.asset.service.AssetPaging;
import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.support.error.ValidationException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class VoiceLibraryService {
    private static final Set<String> TAG_TYPES = Set.of("CHARACTER_TYPE", "VOICE_STYLE", "TONE", "EMOTION");

    private final AssetVoiceRepository voiceRepository;
    private final AssetVoiceTagRepository voiceTagRepository;

    public VoiceLibraryService(
            AssetVoiceRepository voiceRepository, AssetVoiceTagRepository voiceTagRepository) {
        this.voiceRepository = voiceRepository;
        this.voiceTagRepository = voiceTagRepository;
    }

    @Transactional(readOnly = true)
    public PageResult<VoiceView> list(
            LocalPrincipal actor,
            int page,
            int size,
            String keyword,
            String language,
            String gender,
            String tagType,
            String tagCode) {
        AssetPaging.validate(page, size);
        String normalizedTagType = normalizeTagType(tagType);
        String normalizedTagCode = StringUtils.hasText(tagCode) ? tagCode.trim() : null;
        if (normalizedTagCode != null && normalizedTagType == null) {
            throw new ValidationException(
                    "INVALID_VOICE_TAG_FILTER", "tagType is required when tagCode is provided.");
        }
        Page<AssetVoiceEntity> result = voiceRepository.search(
                actor.id(),
                StringUtils.hasText(keyword) ? keyword.trim() : null,
                StringUtils.hasText(language) ? language.trim() : null,
                StringUtils.hasText(gender) ? gender.trim() : null,
                normalizedTagType,
                normalizedTagCode,
                PageRequest.of(page, size));
        List<AssetVoiceEntity> voices = result.getContent();
        Map<Long, List<AssetVoiceTagEntity>> tagsByVoice = new LinkedHashMap<>();
        if (!voices.isEmpty()) {
            List<Long> ids = voices.stream().map(AssetVoiceEntity::getId).toList();
            for (AssetVoiceTagEntity tag : voiceTagRepository
                    .findByVoiceIdInOrderByTagTypeAscTagNameAsc(ids)) {
                tagsByVoice.computeIfAbsent(tag.getVoiceId(), ignored -> new ArrayList<>()).add(tag);
            }
        }
        List<VoiceView> items = voices.stream()
                .map(voice -> toView(voice, tagsByVoice.getOrDefault(voice.getId(), List.of())))
                .toList();
        return new PageResult<>(items, page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public VoiceTagBundleResponse tags() {
        Map<String, List<VoiceTagOption>> grouped = new LinkedHashMap<>();
        for (String type : List.of("CHARACTER_TYPE", "VOICE_STYLE", "TONE", "EMOTION")) {
            grouped.put(type, new ArrayList<>());
        }
        for (Object[] row : voiceTagRepository.findDistinctTags()) {
            String type = (String) row[0];
            String code = (String) row[1];
            String name = (String) row[2];
            List<VoiceTagOption> options = grouped.get(type);
            if (options != null) {
                options.add(new VoiceTagOption(code, name));
            }
        }
        return new VoiceTagBundleResponse(
                grouped.get("CHARACTER_TYPE"),
                grouped.get("VOICE_STYLE"),
                grouped.get("TONE"),
                grouped.get("EMOTION"),
                List.of("zh-CN", "en-US", "ja-JP"),
                List.of("female", "male", "neutral"),
                List.of("child", "teen", "young", "adult", "middle", "elderly"));
    }

    private static String normalizeTagType(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String type = value.trim().toUpperCase(Locale.ROOT);
        if (!TAG_TYPES.contains(type)) {
            throw new ValidationException("INVALID_VOICE_TAG_TYPE", "Voice tag type is not supported.");
        }
        return type;
    }

    private static VoiceView toView(AssetVoiceEntity voice, List<AssetVoiceTagEntity> tags) {
        return new VoiceView(
                voice.getId(),
                voice.getOwnerUserId(),
                voice.getVoiceCode(),
                voice.getVoiceName(),
                voice.getAvatarUrl(),
                voice.getSampleUrl(),
                voice.getLanguage(),
                voice.getGender(),
                voice.getAgeRange(),
                voice.getDescription(),
                voice.getStatus(),
                voice.getSortOrder(),
                tags.stream()
                        .map(tag -> new VoiceTagView(tag.getTagType(), tag.getTagCode(), tag.getTagName()))
                        .toList());
    }

    public record VoiceTagView(String tagType, String tagCode, String tagName) {
    }

    public record VoiceView(
            long id,
            long ownerUserId,
            String voiceCode,
            String voiceName,
            String avatarUrl,
            String sampleUrl,
            String language,
            String gender,
            String ageRange,
            String description,
            String status,
            int sortOrder,
            List<VoiceTagView> tags) {
    }

    public record VoiceTagOption(String code, String name) {
    }

    public record VoiceTagBundleResponse(
            List<VoiceTagOption> characterTypes,
            List<VoiceTagOption> voiceStyles,
            List<VoiceTagOption> tones,
            List<VoiceTagOption> emotions,
            List<String> languages,
            List<String> genders,
            List<String> ageRanges) {
    }
}
