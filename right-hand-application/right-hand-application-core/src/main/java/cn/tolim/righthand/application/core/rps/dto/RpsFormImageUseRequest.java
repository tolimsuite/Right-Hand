package cn.tolim.righthand.application.core.rps.dto;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import lombok.Data;

@Data
public class RpsFormImageUseRequest {
    @jakarta.validation.constraints.NotNull(
            message = "{validation.application_core.asset.audio.dto.reference_audio_list_request.1}")
    private Long projectId;

    private Long imageId;

    private Long id;

    private List<Long> imageIds;

    public Long effectiveImageId() {
        return Objects.nonNull(imageId) ? imageId : id;
    }

    public List<Long> effectiveImageIds() {
        LinkedHashSet<Long> merged = new LinkedHashSet<>();
        if (Objects.nonNull(imageIds)) {
            for (Long one : imageIds) {
                if (Objects.nonNull(one)) {
                    merged.add(one);
                }
            }
        }
        Long single = effectiveImageId();
        if (Objects.nonNull(single)) {
            merged.add(single);
        }
        return new ArrayList<>(merged);
    }

    public boolean hasAnyId() {
        return !effectiveImageIds().isEmpty();
    }

    public int rawIdCount() {
        int cnt = 0;
        if (Objects.nonNull(imageIds)) {
            cnt += imageIds.size();
        }
        if (Objects.nonNull(imageId) || Objects.nonNull(id)) {
            cnt++;
        }
        return cnt;
    }
}
