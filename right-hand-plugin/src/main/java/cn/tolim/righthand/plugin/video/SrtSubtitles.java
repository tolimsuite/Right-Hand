package cn.tolim.righthand.plugin.video;

import cn.tolim.righthand.domain.media.VideoSubtitles;

import java.util.Locale;

final class SrtSubtitles {

    static final String FILE_NAME = "subtitles.srt";

    private SrtSubtitles() {
    }

    static String render(VideoSubtitles subtitles, long offsetMillis) {
        StringBuilder srt = new StringBuilder();
        int index = 1;
        for (VideoSubtitles.Cue cue : subtitles.cues()) {
            srt.append(index++).append('\n');
            srt.append(timestamp(cue.startMs() + offsetMillis)).append(" --> ")
                    .append(timestamp(cue.endMs() + offsetMillis)).append('\n');
            srt.append(cue.text()).append('\n');
            srt.append('\n');
        }
        return srt.toString();
    }

    private static String timestamp(long millis) {
        return String.format(Locale.ROOT, "%02d:%02d:%02d,%03d", millis / 3_600_000, millis % 3_600_000 / 60_000,
                millis % 60_000 / 1_000, millis % 1_000);
    }
}
