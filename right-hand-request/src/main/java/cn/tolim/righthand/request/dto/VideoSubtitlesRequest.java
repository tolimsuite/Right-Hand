package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.domain.media.VideoSubtitles;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.util.List;

public record VideoSubtitlesRequest(
        @NotNull @Size(min = 1, max = VideoSubtitles.MAX_CUES) List<@NotNull @Valid Cue> cues) {

    public VideoSubtitles toSubtitles() {
        return new VideoSubtitles(cues.stream()
                .map(cue -> new VideoSubtitles.Cue(cue.startMs(), cue.endMs(), cue.text()))
                .toList());
    }

    public record Cue(@NotNull @PositiveOrZero Long startMs,
                      @NotNull @PositiveOrZero Long endMs,
                      @NotBlank @Size(max = VideoSubtitles.MAX_TEXT_LENGTH) String text) {
    }
}
