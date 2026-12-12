package cn.tolim.righthand.plugin.video;

import cn.tolim.righthand.domain.media.VideoCompositionOperation;
import cn.tolim.righthand.domain.media.VideoSubtitles;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VideoCompositionCommandsTest {

    private static final VideoSubtitles SUBTITLES = new VideoSubtitles(
            List.of(new VideoSubtitles.Cue(0L, 1500L, "Hello")));

    @Test
    void concatReencodesTheListFileIntoOneMp4() {
        assertEquals(List.of(
                "-nostdin", "-y", "-hide_banner", "-loglevel", "error",
                "-f", "concat", "-safe", "0", "-i", "concat.txt",
                "-c:v", "libx264", "-preset", "veryfast", "-pix_fmt", "yuv420p",
                "-c:a", "aac", "-movflags", "+faststart", "output.mp4"),
                VideoCompositionCommands.concat());
    }

    @Test
    void concatBurnsTheSubtitleFileBeforeReencoding() {
        assertEquals(List.of(
                "-nostdin", "-y", "-hide_banner", "-loglevel", "error",
                "-f", "concat", "-safe", "0", "-i", "concat.txt",
                "-vf", "subtitles=subtitles.srt",
                "-c:v", "libx264", "-preset", "veryfast", "-pix_fmt", "yuv420p",
                "-c:a", "aac", "-movflags", "+faststart", "output.mp4"),
                VideoCompositionCommands.concat(SUBTITLES));
    }

    @Test
    void concatStreamCopyReusesTheListWithoutReencoding() {
        assertEquals(List.of(
                "-nostdin", "-y", "-hide_banner", "-loglevel", "error",
                "-f", "concat", "-safe", "0", "-i", "concat.txt",
                "-c", "copy", "-movflags", "+faststart", "output.mp4"),
                VideoCompositionCommands.concatCopy());
    }

    @Test
    void concatListReferencesTheGeneratedInputNamesInOrder() {
        assertEquals("file 'input-0.mp4'\nfile 'input-1.mp4'\nfile 'input-2.mp4'\n",
                VideoCompositionCommands.concatList(3));
    }

    @Test
    void trimSeeksAfterTheInputAndReencodes() {
        assertEquals(List.of(
                "-nostdin", "-y", "-hide_banner", "-loglevel", "error",
                "-i", "input-0.mp4", "-ss", "0.250", "-to", "1.750",
                "-c:v", "libx264", "-preset", "veryfast", "-pix_fmt", "yuv420p",
                "-c:a", "aac", "-movflags", "+faststart", "output.mp4"),
                VideoCompositionCommands.trim(0.25, 1.75));
    }

    @Test
    void trimBurnsTheSubtitleFileBeforeReencoding() {
        assertEquals(List.of(
                "-nostdin", "-y", "-hide_banner", "-loglevel", "error",
                "-i", "input-0.mp4", "-ss", "0.250", "-to", "1.750",
                "-vf", "subtitles=subtitles.srt",
                "-c:v", "libx264", "-preset", "veryfast", "-pix_fmt", "yuv420p",
                "-c:a", "aac", "-movflags", "+faststart", "output.mp4"),
                VideoCompositionCommands.trim(0.25, 1.75, SUBTITLES));
    }

    @Test
    void frameExtractsExactlyOnePng() {
        assertEquals(List.of(
                "-nostdin", "-y", "-hide_banner", "-loglevel", "error",
                "-i", "input-0.mp4", "-ss", "0.500", "-frames:v", "1", "-an", "frame.png"),
                VideoCompositionCommands.frame(0.5));
    }

    @Test
    void inputNamesAreGeneratedAndNeverDerivedFromCallerData() {
        for (int index = 0; index < VideoCompositionOperation.MAX_CONCAT_INPUTS; index++) {
            String name = VideoCompositionCommands.inputName(index);
            assertTrue(name.matches("^input-\\d+\\.mp4$"), name);
        }
    }

    @Test
    void argumentsCarryNoShellSyntax() {
        List<List<String>> commands = List.of(VideoCompositionCommands.concat(), VideoCompositionCommands.concatCopy(),
                VideoCompositionCommands.concat(SUBTITLES), VideoCompositionCommands.trim(0.0, 3600.0),
                VideoCompositionCommands.trim(0.0, 3600.0, SUBTITLES), VideoCompositionCommands.frame(0.0));

        for (List<String> command : commands) {
            assertFalse(command.isEmpty());
            for (String argument : command) {
                assertFalse(argument.contains(";"), argument);
                assertFalse(argument.contains("$"), argument);
                assertFalse(argument.contains("|"), argument);
                assertFalse(argument.contains("&"), argument);
                assertFalse(argument.contains("\n"), argument);
            }
        }
    }
}
