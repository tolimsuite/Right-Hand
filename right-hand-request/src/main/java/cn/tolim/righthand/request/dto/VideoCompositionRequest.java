package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.media.VideoCompositionOperation;
import cn.tolim.righthand.domain.media.VideoSubtitles;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record VideoCompositionRequest(
        @NotNull VideoCompositionOperationRequest operation,
        @NotNull @Size(min = 1, max = VideoCompositionOperation.MAX_CONCAT_INPUTS) List<@NotBlank String> assetIds,
        @DecimalMin("0.0") Double startSeconds,
        @DecimalMin("0.0") Double endSeconds,
        @DecimalMin("0.0") Double frameAtSeconds,
        @Valid VideoSubtitlesRequest subtitles) {

    public VideoCompositionOperation toOperation() {
        if (operation != VideoCompositionOperationRequest.CONCAT && assetIds.size() != 1) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, "assetIds");
        }
        VideoSubtitles cues = subtitles == null ? VideoSubtitles.none() : subtitles.toSubtitles();
        return switch (operation) {
            case CONCAT -> new VideoCompositionOperation.Concat(assetIds.stream().map(Id::of).toList(), cues);
            case TRIM -> new VideoCompositionOperation.Trim(Id.of(assetIds.getFirst()),
                    require(startSeconds, "startSeconds"), require(endSeconds, "endSeconds"), cues);
            case FRAME -> {
                // A single frame has no timeline to carry cues.
                if (!cues.isEmpty()) {
                    throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, "subtitles");
                }
                yield new VideoCompositionOperation.Frame(Id.of(assetIds.getFirst()),
                        require(frameAtSeconds, "frameAtSeconds"));
            }
        };
    }

    private static double require(Double seconds, String name) {
        if (seconds == null) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, name);
        }
        return seconds;
    }
}
