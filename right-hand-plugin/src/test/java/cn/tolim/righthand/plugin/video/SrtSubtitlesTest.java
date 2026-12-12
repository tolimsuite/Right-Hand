package cn.tolim.righthand.plugin.video;

import cn.tolim.righthand.domain.media.VideoSubtitles;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SrtSubtitlesTest {

    @Test
    void rendersIndexedBlocksWithCommaSeparatedMilliseconds() {
        VideoSubtitles subtitles = new VideoSubtitles(List.of(
                new VideoSubtitles.Cue(0L, 1500L, "Hello"),
                new VideoSubtitles.Cue(1500L, 61_250L, "World")));

        assertEquals("""
                1
                00:00:00,000 --> 00:00:01,500
                Hello

                2
                00:00:01,500 --> 00:01:01,250
                World

                """, SrtSubtitles.render(subtitles, 0L));
    }

    @Test
    void shiftsEveryCueByTheRequestedOffset() {
        VideoSubtitles subtitles = new VideoSubtitles(List.of(new VideoSubtitles.Cue(0L, 1000L, "Shifted")));

        assertEquals("""
                1
                00:00:00,250 --> 00:00:01,250
                Shifted

                """, SrtSubtitles.render(subtitles, 250L));
    }

    @Test
    void formatsHoursAtTheUpperCueBound() {
        VideoSubtitles subtitles = new VideoSubtitles(
                List.of(new VideoSubtitles.Cue(3_599_999L, 3_600_000L, "Late")));

        assertEquals("""
                1
                00:59:59,999 --> 01:00:00,000
                Late

                """, SrtSubtitles.render(subtitles, 0L));
    }

    @Test
    void rendersNothingForEmptyCues() {
        assertEquals("", SrtSubtitles.render(VideoSubtitles.none(), 0L));
    }
}
