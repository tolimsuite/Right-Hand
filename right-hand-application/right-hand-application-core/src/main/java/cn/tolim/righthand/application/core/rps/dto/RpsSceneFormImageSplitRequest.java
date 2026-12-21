package cn.tolim.righthand.application.core.rps.dto;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import lombok.Data;

@Data
public class RpsSceneFormImageSplitRequest {
    @jakarta.validation.constraints.NotNull(
            message = "{validation.application_core.asset.audio.dto.reference_audio_list_request.1}")
    private Long projectId;

    private Long sourceImageId;

    private List<Long> sourceImageIds;

    public List<Long> effectiveSourceIds() {
        LinkedHashSet<Long> merged = new LinkedHashSet<>();
        if (Objects.nonNull(sourceImageIds)) {
            for (Long one : sourceImageIds) {
                if (Objects.nonNull(one)) {
                    merged.add(one);
                }
            }
        }
        if (Objects.nonNull(sourceImageId)) {
            merged.add(sourceImageId);
        }
        return new ArrayList<>(merged);
    }

    public int rawIdCount() {
        int cnt = 0;
        if (Objects.nonNull(sourceImageIds)) {
            cnt += sourceImageIds.size();
        }
        if (Objects.nonNull(sourceImageId)) {
            cnt++;
        }
        return cnt;
    }
}
