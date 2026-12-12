package cn.tolim.righthand.domain.media;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VideoSubtitlesTest {

    @Test
    void keepsTheCueOrderAndExposesEmptiness() {
        VideoSubtitles subtitles = new VideoSubtitles(List.of(
                new VideoSubtitles.Cue(0L, 500L, "First"),
                new VideoSubtitles.Cue(500L, 1500L, "Second")));

        assertEquals(List.of("First", "Second"),
                subtitles.cues().stream().map(VideoSubtitles.Cue::text).toList());
        assertTrue(VideoSubtitles.none().isEmpty());
    }

    @Test
    void rejectsAbsentOrNullCues() {
        assertInvalidArgument(() -> new VideoSubtitles(null));
        assertInvalidArgument(() -> new VideoSubtitles(Arrays.asList(
                new VideoSubtitles.Cue(0L, 500L, "First"), null)));
    }

    @Test
    void rejectsMoreCuesThanTheLimit() {
        List<VideoSubtitles.Cue> cues = IntStream.range(0, VideoSubtitles.MAX_CUES + 1)
                .mapToObj(index -> new VideoSubtitles.Cue(0L, 500L, "Cue"))
                .toList();

        assertInvalidArgument(() -> new VideoSubtitles(cues));
    }

    @Test
    void acceptsTheCueUpperBound() {
        List<VideoSubtitles.Cue> cues = IntStream.range(0, VideoSubtitles.MAX_CUES)
                .mapToObj(index -> new VideoSubtitles.Cue(0L, 500L, "Cue"))
                .toList();

        assertEquals(VideoSubtitles.MAX_CUES, new VideoSubtitles(cues).cues().size());
    }

    @Test
    void rejectsCuesWithoutAForwardTimeline() {
        assertInvalidArgument(() -> new VideoSubtitles.Cue(-1L, 500L, "Text"));
        assertInvalidArgument(() -> new VideoSubtitles.Cue(500L, 500L, "Text"));
        assertInvalidArgument(() -> new VideoSubtitles.Cue(500L, 100L, "Text"));
        assertInvalidArgument(() -> new VideoSubtitles.Cue(0L,
                Math.round(VideoCompositionOperation.MAX_SECONDS * 1000.0) + 1, "Text"));
    }

    @Test
    void rejectsBlankTextAndOversizedText() {
        assertInvalidArgument(() -> new VideoSubtitles.Cue(0L, 500L, " "));
        assertInvalidArgument(() -> new VideoSubtitles.Cue(0L, 500L, "x".repeat(
                VideoSubtitles.MAX_TEXT_LENGTH + 1)));
    }

    @Test
    void rejectsTextThatWouldBreakTheSrtBlockOrCarryAssTags() {
        assertInvalidArgument(() -> new VideoSubtitles.Cue(0L, 500L, "two\nlines"));
        assertInvalidArgument(() -> new VideoSubtitles.Cue(0L, 500L, "two\rlines"));
        assertInvalidArgument(() -> new VideoSubtitles.Cue(0L, 500L, "{\\fs64}styled"));
        assertInvalidArgument(() -> new VideoSubtitles.Cue(0L, 500L, "styled{}"));
    }

    private static void assertInvalidArgument(ThrowingCall call) {
        BizException exception = assertThrows(BizException.class, call::run);
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
    }

    @FunctionalInterface
    private interface ThrowingCall {

        void run();
    }
}
