package cn.tolim.righthand.domain.media;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VideoCompositionOperationTest {

    private static final Id FIRST = Id.of("11111111-1111-1111-1111-111111111111");
    private static final Id SECOND = Id.of("22222222-2222-2222-2222-222222222222");

    @Test
    void concatKeepsTheInputOrder() {
        VideoCompositionOperation.Concat concat = new VideoCompositionOperation.Concat(List.of(FIRST, SECOND));

        assertEquals(List.of(FIRST, SECOND), concat.inputAssetIds());
    }

    @Test
    void concatRequiresAtLeastTwoInputs() {
        assertInvalidArgument(() -> new VideoCompositionOperation.Concat(List.of(FIRST)));
        assertInvalidArgument(() -> new VideoCompositionOperation.Concat(List.of()));
    }

    @Test
    void concatRejectsMoreThanTenInputs() {
        List<Id> assetIds = IntStream.range(0, VideoCompositionOperation.MAX_CONCAT_INPUTS + 1)
                .mapToObj(index -> FIRST).toList();

        assertInvalidArgument(() -> new VideoCompositionOperation.Concat(assetIds));
    }

    @Test
    void concatAcceptsTheUpperInputBound() {
        List<Id> assetIds = IntStream.range(0, VideoCompositionOperation.MAX_CONCAT_INPUTS)
                .mapToObj(index -> FIRST).toList();

        assertEquals(VideoCompositionOperation.MAX_CONCAT_INPUTS,
                new VideoCompositionOperation.Concat(assetIds).inputAssetIds().size());
    }

    @Test
    void concatRejectsAbsentInputs() {
        assertInvalidArgument(() -> new VideoCompositionOperation.Concat(null));
        assertInvalidArgument(() -> new VideoCompositionOperation.Concat(Arrays.asList(FIRST, null)));
    }

    @Test
    void trimCarriesTheSingleInput() {
        VideoCompositionOperation.Trim trim = new VideoCompositionOperation.Trim(FIRST, 0.5, 2.0);

        assertEquals(List.of(FIRST), trim.inputAssetIds());
    }

    @Test
    void trimBoundsAreInclusiveOnTheStartAndExclusiveOnTheEnd() {
        assertEquals(0.0, new VideoCompositionOperation.Trim(FIRST, 0.0, 0.001).startSeconds());
        assertInvalidArgument(() -> new VideoCompositionOperation.Trim(FIRST, 1.0, 1.0));
        assertInvalidArgument(() -> new VideoCompositionOperation.Trim(FIRST, 2.0, 1.0));
    }

    @Test
    void trimRejectsNegativeOrUnboundedSeconds() {
        assertInvalidArgument(() -> new VideoCompositionOperation.Trim(FIRST, -0.1, 1.0));
        assertInvalidArgument(() -> new VideoCompositionOperation.Trim(FIRST, 0.0, -1.0));
        assertInvalidArgument(() -> new VideoCompositionOperation.Trim(FIRST, 0.0,
                VideoCompositionOperation.MAX_SECONDS + 1.0));
        assertInvalidArgument(() -> new VideoCompositionOperation.Trim(FIRST, Double.NaN, 1.0));
        assertInvalidArgument(() -> new VideoCompositionOperation.Trim(FIRST, 0.0, Double.POSITIVE_INFINITY));
    }

    @Test
    void trimRequiresAnInput() {
        assertInvalidArgument(() -> new VideoCompositionOperation.Trim(null, 0.0, 1.0));
    }

    @Test
    void frameCarriesTheSingleInput() {
        VideoCompositionOperation.Frame frame = new VideoCompositionOperation.Frame(FIRST, 0.75);

        assertEquals(List.of(FIRST), frame.inputAssetIds());
        assertEquals(0.75, frame.frameAtSeconds());
    }

    @Test
    void frameRejectsNegativeOrUnboundedSeconds() {
        assertInvalidArgument(() -> new VideoCompositionOperation.Frame(FIRST, -0.1));
        assertInvalidArgument(() -> new VideoCompositionOperation.Frame(FIRST,
                VideoCompositionOperation.MAX_SECONDS + 0.5));
        assertInvalidArgument(() -> new VideoCompositionOperation.Frame(FIRST, Double.NaN));
    }

    @Test
    void frameRequiresAnInput() {
        assertInvalidArgument(() -> new VideoCompositionOperation.Frame(null, 0.0));
    }

    @Test
    void concatAndTrimCarryTheOptionalSubtitles() {
        VideoSubtitles subtitles = new VideoSubtitles(List.of(new VideoSubtitles.Cue(0L, 500L, "Hello")));

        VideoCompositionOperation.Concat concat = new VideoCompositionOperation.Concat(List.of(FIRST, SECOND),
                subtitles);
        VideoCompositionOperation.Trim trim = new VideoCompositionOperation.Trim(FIRST, 0.0, 1.0, subtitles);

        assertEquals(subtitles, concat.subtitles());
        assertEquals(subtitles, trim.subtitles());
        assertTrue(new VideoCompositionOperation.Concat(List.of(FIRST, SECOND)).subtitles().isEmpty());
        assertTrue(new VideoCompositionOperation.Trim(FIRST, 0.0, 1.0).subtitles().isEmpty());
    }

    @Test
    void concatAndTrimRejectAbsentSubtitles() {
        assertInvalidArgument(() -> new VideoCompositionOperation.Concat(List.of(FIRST, SECOND), null));
        assertInvalidArgument(() -> new VideoCompositionOperation.Trim(FIRST, 0.0, 1.0, null));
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
