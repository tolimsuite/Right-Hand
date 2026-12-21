package cn.tolim.righthand.application.core.voice.util;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardAudioReferenceResolver;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardAudioReferenceResolver.DialogueSegment;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class DialogueSubtitleFormatter {
    private static final StoryboardAudioReferenceResolver RESOLVER = new StoryboardAudioReferenceResolver();

    private static final Pattern DISPLAY_LINE = Pattern.compile("^([^：:\\r\\n]{1,40})[：:](.+)$");

    private static final Pattern ESCAPED_LINE_BREAK = Pattern.compile("\\\\r\\\\n|\\\\n|\\\\r");

    private static final Pattern NATURAL_SPEECH_LINE =
            Pattern.compile("^([^：:\\r\\n]{1,40}?)(?:说|说道|问|询问|回答|答道|解释|强调|提醒|补充|总结)\\s*[：:]?\\s*"
                    + "[\\\"“「『](.+?)[\\\"”」』]\\s*(?:[\\[【]\\s*镜头\\s*\\d+\\s*[\\]】])?\\s*$");

    private static final Pattern SPEAKER_MODIFIER_SUFFIX =
            Pattern.compile("(?:担忧|焦急|急切|耐心|专业|客观|和蔼|严肃|认真|温和|平静|肯定|清晰|疑惑|关切|郑重|低声|大声|轻声|微笑)(?:地)?$");

    private static final Pattern SHOT_MARKER = Pattern.compile("\\s*[\\[【]\\s*镜头\\s*\\d+\\s*[\\]】]\\s*$");

    private static final Pattern SUBTITLE_PUNCTUATION = Pattern.compile("[，,。.!！?？；;、：:“”‘’\\\"'…（）()【】\\[\\]《》<>]");

    private DialogueSubtitleFormatter() {}

    public static String format(String rawText) {
        if (StrUtil.isBlank(rawText)) {
            return null;
        }
        String normalizedText = ESCAPED_LINE_BREAK.matcher(rawText).replaceAll("\n");
        if (DialogueTextSanitizer.isNoDialoguePlaceholder(normalizedText)) {
            return null;
        }
        List<DialogueSegment> segments = RESOLVER.parse(normalizedText);
        if (CollectionUtil.isEmpty(segments)) {
            return null;
        }
        List<String> lines = new ArrayList<>(segments.size());
        for (DialogueSegment segment : segments) {
            if (StrUtil.isBlank(segment.getText())) {
                continue;
            }
            if (StrUtil.isNotBlank(segment.getRoleName())) {
                String line = formatCue(segment.getRoleName(), segment.getText());
                if (StrUtil.isNotBlank(line)) {
                    lines.add(line);
                }
            } else {
                String segmentText = segment.getText().trim();
                Matcher naturalSpeech = NATURAL_SPEECH_LINE.matcher(segmentText);
                Matcher display = DISPLAY_LINE.matcher(segmentText);
                String line;
                if (naturalSpeech.matches()) {
                    String speaker = SPEAKER_MODIFIER_SUFFIX
                            .matcher(naturalSpeech.group(1).trim())
                            .replaceFirst("");
                    line = formatCue(speaker, naturalSpeech.group(2));
                } else {
                    line = display.matches()
                            ? formatCue(display.group(1), display.group(2))
                            : formatCue("旁白", segmentText);
                }
                if (StrUtil.isNotBlank(line)) {
                    lines.add(line);
                }
            }
        }
        if (CollectionUtil.isEmpty(lines)) {
            return null;
        }
        return String.join("\n", lines);
    }

    public static String formatCue(String speaker, String text) {
        String body = sanitizeSpokenText(text);
        if (StrUtil.isBlank(body)) {
            return null;
        }
        String displaySpeaker = StrUtil.blankToDefault(
                        speaker, Messages.get("error.application_core.compose.util.subtitle_speaker_matcher.1"))
                .trim();
        return displaySpeaker + "：" + body;
    }

    public static String sanitizeSpokenText(String text) {
        if (StrUtil.isBlank(text)) {
            return null;
        }
        String cleaned = SHOT_MARKER.matcher(text).replaceFirst("");
        cleaned = SUBTITLE_PUNCTUATION.matcher(cleaned).replaceAll("");
        cleaned = cleaned.replaceAll("\\s+", " ").trim();
        return StrUtil.isBlank(cleaned) ? null : cleaned;
    }
}
