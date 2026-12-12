package cn.tolim.righthand.plugin.video;

import cn.tolim.righthand.domain.media.VideoSubtitles;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class VideoCompositionCommands {

    static final String CONCAT_LIST_NAME = "concat.txt";
    static final String OUTPUT_VIDEO_NAME = "output.mp4";
    static final String OUTPUT_FRAME_NAME = "frame.png";

    private VideoCompositionCommands() {
    }

    static String inputName(int index) {
        return "input-" + index + ".mp4";
    }

    static String concatList(int inputCount) {
        StringBuilder list = new StringBuilder();
        for (int index = 0; index < inputCount; index++) {
            list.append("file '").append(inputName(index)).append("'\n");
        }
        return list.toString();
    }

    static List<String> concat() {
        return concat(VideoSubtitles.none());
    }

    static List<String> concat(VideoSubtitles subtitles) {
        return videoOutput(concatInput(), subtitles);
    }

    static List<String> concatCopy() {
        List<String> arguments = concatInput();
        arguments.add("-c");
        arguments.add("copy");
        arguments.add("-movflags");
        arguments.add("+faststart");
        arguments.add(OUTPUT_VIDEO_NAME);
        return arguments;
    }

    private static List<String> concatInput() {
        List<String> arguments = baseArguments();
        arguments.add("-f");
        arguments.add("concat");
        arguments.add("-safe");
        arguments.add("0");
        arguments.add("-i");
        arguments.add(CONCAT_LIST_NAME);
        return arguments;
    }

    static List<String> trim(double startSeconds, double endSeconds) {
        return trim(startSeconds, endSeconds, VideoSubtitles.none());
    }

    static List<String> trim(double startSeconds, double endSeconds, VideoSubtitles subtitles) {
        List<String> arguments = baseArguments();
        arguments.add("-i");
        arguments.add(inputName(0));
        arguments.add("-ss");
        arguments.add(seconds(startSeconds));
        arguments.add("-to");
        arguments.add(seconds(endSeconds));
        return videoOutput(arguments, subtitles);
    }

    static List<String> frame(double frameAtSeconds) {
        List<String> arguments = baseArguments();
        arguments.add("-i");
        arguments.add(inputName(0));
        arguments.add("-ss");
        arguments.add(seconds(frameAtSeconds));
        arguments.add("-frames:v");
        arguments.add("1");
        arguments.add("-an");
        arguments.add(OUTPUT_FRAME_NAME);
        return arguments;
    }

    private static List<String> baseArguments() {
        List<String> arguments = new ArrayList<>();
        arguments.add("-nostdin");
        arguments.add("-y");
        arguments.add("-hide_banner");
        arguments.add("-loglevel");
        arguments.add("error");
        return arguments;
    }

    private static List<String> videoOutput(List<String> arguments, VideoSubtitles subtitles) {
        if (!subtitles.isEmpty()) {
            arguments.add("-vf");
            arguments.add("subtitles=" + SrtSubtitles.FILE_NAME);
        }
        arguments.add("-c:v");
        arguments.add("libx264");
        arguments.add("-preset");
        arguments.add("veryfast");
        arguments.add("-pix_fmt");
        arguments.add("yuv420p");
        arguments.add("-c:a");
        arguments.add("aac");
        arguments.add("-movflags");
        arguments.add("+faststart");
        arguments.add(OUTPUT_VIDEO_NAME);
        return arguments;
    }

    private static String seconds(double seconds) {
        return String.format(Locale.ROOT, "%.3f", seconds);
    }
}
