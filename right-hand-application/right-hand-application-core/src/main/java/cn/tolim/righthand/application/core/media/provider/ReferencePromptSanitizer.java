package cn.tolim.righthand.application.core.media.provider;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class ReferencePromptSanitizer {

    private ReferencePromptSanitizer() {}

    private static final Pattern REF_PLACEHOLDER = Pattern.compile("@图片(\\d+)\\[([^\\]]*)\\]");

    private static final Pattern MAPPING_SECTION = Pattern.compile("\\n?-{2,}\\s*参考图映射\\s*-{2,}[\\s\\S]*$");

    private static final Pattern AUDIO_REF_PLACEHOLDER = Pattern.compile("@音频(\\d+)\\[([^\\]]*)\\]");

    private static final String AUDIO_NAME_PREFIX = "音频-";

    private static final Pattern STRAY_AT_MARKER = Pattern.compile("@(?=\\S)");

    private static final Pattern SEEDANCE_INDEX_REF = Pattern.compile("@(image|video|audio)(\\d+)\\b");

    private static final Pattern WAN3_INDEX_REF = Pattern.compile("@?(image|video|audio)(\\d+)(?!\\d)");
    private static final Pattern WAN3_CHINESE_INDEX_REF = Pattern.compile("@(图片|图|视频|音频)(\\d+)(?!\\d)");

    private static final Pattern AGNES25_OFFICIAL_REF =
            Pattern.compile("<(Picture|Audio|Video)\\s+(\\d+)>", Pattern.CASE_INSENSITIVE);
    private static final Pattern AGNES25_INDEX_REF =
            Pattern.compile("@(image|video|audio)(\\d+)(?!\\d)", Pattern.CASE_INSENSITIVE);
    private static final Pattern AGNES25_CHINESE_INDEX_REF = Pattern.compile("@(图片|图|视频|音频)(\\d+)(?!\\d)");

    private static final Pattern SEEDANCE_STRAY_AT_MARKER = Pattern.compile("@(?!(?:image|video|audio)\\d+\\b)(?=\\S)");

    public static String sanitize(String prompt, int dispatchedImageMax, int dispatchedAudioMax) {
        if (StrUtil.isBlank(prompt)) {
            return prompt;
        }
        String cleaned = MAPPING_SECTION.matcher(prompt).replaceAll("");
        cleaned = applyPlaceholder(cleaned, REF_PLACEHOLDER, "图片", dispatchedImageMax, null);
        cleaned = applyPlaceholder(cleaned, AUDIO_REF_PLACEHOLDER, "音频", dispatchedAudioMax, AUDIO_NAME_PREFIX);
        cleaned = STRAY_AT_MARKER.matcher(cleaned).replaceAll("");
        return cleaned.strip();
    }

    private static String applyPlaceholder(
            String prompt, Pattern pattern, String kindLabel, int dispatchedMax, String namePrefix) {
        Matcher matcher = pattern.matcher(prompt);
        StringBuffer rewritten = new StringBuffer();
        int degraded = 0;
        while (matcher.find()) {
            int index;
            try {
                index = Integer.parseInt(matcher.group(1));
            } catch (NumberFormatException ex) {
                index = Integer.MAX_VALUE;
            }
            String replacement;
            if (index >= 1 && index <= dispatchedMax) {
                replacement = kindLabel + index;
            } else {
                replacement = degradeName(matcher.group(2), namePrefix);
                degraded++;
            }
            matcher.appendReplacement(rewritten, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(rewritten);
        if (degraded > 0) {
            log.info(Messages.get(
                    "log.application_core.media.provider.reference_prompt_sanitizer.1",
                    kindLabel,
                    dispatchedMax,
                    degraded));
        }
        return rewritten.toString();
    }

    private static String degradeName(String rawName, String namePrefix) {
        String name = StrUtil.trimToEmpty(rawName);
        if (StrUtil.isNotBlank(namePrefix) && name.startsWith(namePrefix)) {
            name = name.substring(namePrefix.length());
        }
        return StrUtil.trimToEmpty(name);
    }

    public static void sanitizeInPlace(MediaImageGenerateRequest request, int dispatchedImageMax) {
        if (request == null) {
            return;
        }
        String original = request.getPrompt();
        String cleaned = sanitize(original, dispatchedImageMax, 0);
        if (!StrUtil.equals(original, cleaned)) {
            request.setPrompt(cleaned);
        }
    }

    public static void sanitizeInPlace(
            MediaVideoGenerateRequest request, int dispatchedImageMax, int dispatchedAudioMax) {
        if (request == null) {
            return;
        }
        String original = request.getPrompt();
        String cleaned = sanitize(original, dispatchedImageMax, dispatchedAudioMax);
        if (!StrUtil.equals(original, cleaned)) {
            request.setPrompt(cleaned);
        }
    }

    public static String sanitizeForSeedance(
            String prompt, int dispatchedImageCount, int dispatchedVideoCount, int dispatchedAudioCount) {
        return sanitizeForIndexedMedia(prompt, dispatchedImageCount, dispatchedVideoCount, dispatchedAudioCount);
    }

    public static String sanitizeForWan3(String prompt, int imageCount, int videoCount, int audioCount) {
        if (StrUtil.isBlank(prompt)) {
            return prompt;
        }
        String cleaned = MAPPING_SECTION.matcher(prompt).replaceAll("");
        cleaned = applyPlaceholder(cleaned, REF_PLACEHOLDER, "图", imageCount, null);
        cleaned = applyPlaceholder(cleaned, AUDIO_REF_PLACEHOLDER, "音频", audioCount, AUDIO_NAME_PREFIX);
        cleaned = rewriteWan3ChineseRefs(cleaned, imageCount, videoCount, audioCount);
        Matcher matcher = WAN3_INDEX_REF.matcher(cleaned);
        StringBuffer rewritten = new StringBuffer();
        while (matcher.find()) {
            String kind = matcher.group(1);
            int index = parseIndex(matcher.group(2));
            int max = "image".equals(kind) ? imageCount : "video".equals(kind) ? videoCount : audioCount;
            String label = "image".equals(kind) ? "图" : "video".equals(kind) ? "视频" : "音频";
            String replacement = index >= 1 && index <= max ? label + index : label + matcher.group(2);
            matcher.appendReplacement(rewritten, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(rewritten);
        return STRAY_AT_MARKER.matcher(rewritten.toString()).replaceAll("").strip();
    }

    public static String sanitizeForAgnes25(String prompt, int imageCount, int videoCount, int audioCount) {
        if (StrUtil.isBlank(prompt)) {
            return prompt;
        }
        String cleaned = MAPPING_SECTION.matcher(prompt).replaceAll("");
        cleaned = applyAgnes25Placeholder(cleaned, REF_PLACEHOLDER, "Picture", imageCount, null);
        cleaned = applyAgnes25Placeholder(cleaned, AUDIO_REF_PLACEHOLDER, "Audio", audioCount, AUDIO_NAME_PREFIX);
        cleaned = rewriteAgnes25ChineseRefs(cleaned, imageCount, videoCount, audioCount);
        cleaned = rewriteAgnes25IndexedRefs(cleaned, imageCount, videoCount, audioCount);
        cleaned = rewriteAgnes25OfficialRefs(cleaned, imageCount, videoCount, audioCount);
        return STRAY_AT_MARKER.matcher(cleaned).replaceAll("").strip();
    }

    private static String applyAgnes25Placeholder(
            String prompt, Pattern pattern, String kind, int count, String namePrefix) {
        Matcher matcher = pattern.matcher(prompt);
        StringBuffer rewritten = new StringBuffer();
        while (matcher.find()) {
            int index = parseIndex(matcher.group(1));
            String replacement = index >= 1 && index <= count
                    ? "<" + kind + " " + index + ">"
                    : degradeName(matcher.group(2), namePrefix);
            matcher.appendReplacement(rewritten, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(rewritten);
        return rewritten.toString();
    }

    private static String rewriteAgnes25ChineseRefs(String prompt, int imageCount, int videoCount, int audioCount) {
        Matcher matcher = AGNES25_CHINESE_INDEX_REF.matcher(prompt);
        StringBuffer rewritten = new StringBuffer();
        while (matcher.find()) {
            String rawKind = matcher.group(1);
            String kind = "视频".equals(rawKind) ? "Video" : "音频".equals(rawKind) ? "Audio" : "Picture";
            int max = "Video".equals(kind) ? videoCount : "Audio".equals(kind) ? audioCount : imageCount;
            int index = parseIndex(matcher.group(2));
            String replacement =
                    index >= 1 && index <= max ? "<" + kind + " " + index + ">" : rawKind + matcher.group(2);
            matcher.appendReplacement(rewritten, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(rewritten);
        return rewritten.toString();
    }

    private static String rewriteAgnes25IndexedRefs(String prompt, int imageCount, int videoCount, int audioCount) {
        Matcher matcher = AGNES25_INDEX_REF.matcher(prompt);
        StringBuffer rewritten = new StringBuffer();
        while (matcher.find()) {
            String rawKind = matcher.group(1).toLowerCase();
            String kind = "video".equals(rawKind) ? "Video" : "audio".equals(rawKind) ? "Audio" : "Picture";
            int max = "Video".equals(kind) ? videoCount : "Audio".equals(kind) ? audioCount : imageCount;
            int index = parseIndex(matcher.group(2));
            String replacement =
                    index >= 1 && index <= max ? "<" + kind + " " + index + ">" : rawKind + matcher.group(2);
            matcher.appendReplacement(rewritten, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(rewritten);
        return rewritten.toString();
    }

    private static String rewriteAgnes25OfficialRefs(String prompt, int imageCount, int videoCount, int audioCount) {
        Matcher matcher = AGNES25_OFFICIAL_REF.matcher(prompt);
        StringBuffer rewritten = new StringBuffer();
        while (matcher.find()) {
            String kind = matcher.group(1);
            String normalizedKind =
                    "video".equalsIgnoreCase(kind) ? "Video" : "audio".equalsIgnoreCase(kind) ? "Audio" : "Picture";
            int max = "Video".equals(normalizedKind)
                    ? videoCount
                    : "Audio".equals(normalizedKind) ? audioCount : imageCount;
            int index = parseIndex(matcher.group(2));
            String replacement = index >= 1 && index <= max
                    ? "<" + normalizedKind + " " + index + ">"
                    : normalizedKind + " " + matcher.group(2);
            matcher.appendReplacement(rewritten, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(rewritten);
        return rewritten.toString();
    }

    private static String rewriteWan3ChineseRefs(String prompt, int imageCount, int videoCount, int audioCount) {
        Matcher matcher = WAN3_CHINESE_INDEX_REF.matcher(prompt);
        StringBuffer rewritten = new StringBuffer();
        while (matcher.find()) {
            String kind = matcher.group(1);
            int index = parseIndex(matcher.group(2));
            int max = "视频".equals(kind) ? videoCount : "音频".equals(kind) ? audioCount : imageCount;
            String label = "视频".equals(kind) ? "视频" : "音频".equals(kind) ? "音频" : "图";
            String replacement = index >= 1 && index <= max ? label + index : label + matcher.group(2);
            matcher.appendReplacement(rewritten, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(rewritten);
        return rewritten.toString();
    }

    public static String sanitizeForIndexedMedia(
            String prompt, int dispatchedImageCount, int dispatchedVideoCount, int dispatchedAudioCount) {
        if (StrUtil.isBlank(prompt)) {
            return prompt;
        }
        String cleaned = MAPPING_SECTION.matcher(prompt).replaceAll("");
        cleaned = applySeedancePlaceholder(cleaned, REF_PLACEHOLDER, "image", dispatchedImageCount, null);
        cleaned = applySeedancePlaceholder(
                cleaned, AUDIO_REF_PLACEHOLDER, "audio", dispatchedAudioCount, AUDIO_NAME_PREFIX);
        cleaned = applySeedanceOfficialRefs(cleaned, dispatchedImageCount, dispatchedVideoCount, dispatchedAudioCount);
        cleaned = SEEDANCE_STRAY_AT_MARKER.matcher(cleaned).replaceAll("");
        return cleaned.strip();
    }

    public static void sanitizeInPlaceForSeedance(
            MediaVideoGenerateRequest request,
            int dispatchedImageCount,
            int dispatchedVideoCount,
            int dispatchedAudioCount) {
        sanitizeInPlaceForIndexedMedia(request, dispatchedImageCount, dispatchedVideoCount, dispatchedAudioCount);
    }

    public static void sanitizeInPlaceForIndexedMedia(
            MediaVideoGenerateRequest request,
            int dispatchedImageCount,
            int dispatchedVideoCount,
            int dispatchedAudioCount) {
        if (request == null) {
            return;
        }
        String original = request.getPrompt();
        String cleaned =
                sanitizeForIndexedMedia(original, dispatchedImageCount, dispatchedVideoCount, dispatchedAudioCount);
        if (!StrUtil.equals(original, cleaned)) {
            request.setPrompt(cleaned);
        }
    }

    private static String applySeedancePlaceholder(
            String prompt, Pattern pattern, String officialKind, int dispatchedCount, String namePrefix) {
        Matcher matcher = pattern.matcher(prompt);
        StringBuffer rewritten = new StringBuffer();
        while (matcher.find()) {
            int index = parseIndex(matcher.group(1));
            String replacement = index >= 1 && index <= dispatchedCount
                    ? "@" + officialKind + index
                    : degradeName(matcher.group(2), namePrefix);
            matcher.appendReplacement(rewritten, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(rewritten);
        return rewritten.toString();
    }

    private static String applySeedanceOfficialRefs(String prompt, int imageCount, int videoCount, int audioCount) {
        Matcher matcher = SEEDANCE_INDEX_REF.matcher(prompt);
        StringBuffer rewritten = new StringBuffer();
        while (matcher.find()) {
            String kind = matcher.group(1);
            int index = parseIndex(matcher.group(2));
            int max = "image".equals(kind) ? imageCount : "video".equals(kind) ? videoCount : audioCount;
            String replacement = index >= 1 && index <= max ? matcher.group() : kind + matcher.group(2);
            matcher.appendReplacement(rewritten, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(rewritten);
        return rewritten.toString();
    }

    private static int parseIndex(String raw) {
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException ex) {
            return Integer.MAX_VALUE;
        }
    }

    public static String sanitizePreservingSubjectRefs(String prompt, int dispatchedImageMax, int dispatchedAudioMax) {
        if (StrUtil.isBlank(prompt)) {
            return prompt;
        }
        String cleaned = MAPPING_SECTION.matcher(prompt).replaceAll("");
        cleaned = applyPlaceholder(cleaned, REF_PLACEHOLDER, "图片", dispatchedImageMax, null);
        cleaned = applyPlaceholder(cleaned, AUDIO_REF_PLACEHOLDER, "音频", dispatchedAudioMax, AUDIO_NAME_PREFIX);
        return cleaned.strip();
    }

    public static void sanitizeInPlacePreservingSubjectRefs(
            MediaVideoGenerateRequest request, int dispatchedImageMax, int dispatchedAudioMax) {
        if (request == null) {
            return;
        }
        String original = request.getPrompt();
        String cleaned = sanitizePreservingSubjectRefs(original, dispatchedImageMax, dispatchedAudioMax);
        if (!StrUtil.equals(original, cleaned)) {
            request.setPrompt(cleaned);
        }
    }
}
