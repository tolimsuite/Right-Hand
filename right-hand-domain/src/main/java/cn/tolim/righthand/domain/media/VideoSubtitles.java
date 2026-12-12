package cn.tolim.righthand.domain.media;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

import java.util.List;

public record VideoSubtitles(List<Cue> cues) {

    public static final int MAX_CUES = 200;
    public static final int MAX_TEXT_LENGTH = 500;
    private static final long MAX_MILLIS = Math.round(VideoCompositionOperation.MAX_SECONDS * 1000.0);

    public VideoSubtitles {
        Validate.notNull(cues, "cues");
        Validate.isTrue(cues.size() <= MAX_CUES, CommunalErrorCode.INVALID_ARGUMENT, "cues");
        Validate.isTrue(cues.stream().allMatch(cue -> cue != null), CommunalErrorCode.INVALID_ARGUMENT, "cues");
        cues = List.copyOf(cues);
    }

    public static VideoSubtitles none() {
        return new VideoSubtitles(List.of());
    }

    public boolean isEmpty() {
        return cues.isEmpty();
    }

    public record Cue(long startMs, long endMs, String text) {

        public Cue {
            Validate.isTrue(startMs >= 0 && startMs <= MAX_MILLIS, CommunalErrorCode.INVALID_ARGUMENT, "startMs");
            Validate.isTrue(endMs > startMs && endMs <= MAX_MILLIS, CommunalErrorCode.INVALID_ARGUMENT, "endMs");
            Validate.notBlank(text, "text");
            Validate.isTrue(text.length() <= MAX_TEXT_LENGTH, CommunalErrorCode.INVALID_ARGUMENT, "text");
            // Braces would be parsed as ASS override tags and line breaks would split the SRT block.
            Validate.isTrue(text.indexOf('{') < 0 && text.indexOf('}') < 0 && text.indexOf('\n') < 0
                    && text.indexOf('\r') < 0, CommunalErrorCode.INVALID_ARGUMENT, "text");
        }
    }
}
