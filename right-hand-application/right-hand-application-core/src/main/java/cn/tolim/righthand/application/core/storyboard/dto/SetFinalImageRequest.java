package cn.tolim.righthand.application.core.storyboard.dto;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import lombok.Data;

@Data
public class SetFinalImageRequest {
    @jakarta.validation.constraints.NotNull(
            message = "{validation.application_core.asset.audio.dto.reference_audio_list_request.1}")
    private Long projectId;

    @jakarta.validation.constraints.NotNull(
            message = "{validation.application_core.storyboard.dto.set_final_image_request.1}")
    private Long episodeId;

    private Long storyboardId;

    private Long recordId;

    private List<Item> items;

    public List<Item> effectiveItems() {
        LinkedHashMap<String, Item> merged = new LinkedHashMap<>();
        if (Objects.nonNull(items)) {
            for (Item it : items) {
                if (Objects.nonNull(it) && Objects.nonNull(it.getStoryboardId()) && Objects.nonNull(it.getRecordId())) {
                    merged.put(it.getStoryboardId() + "|" + it.getRecordId(), it);
                }
            }
        }
        if (Objects.nonNull(storyboardId) && Objects.nonNull(recordId)) {
            merged.put(storyboardId + "|" + recordId, new Item(storyboardId, recordId));
        }
        return new ArrayList<>(merged.values());
    }

    public int rawItemCount() {
        int cnt = 0;
        if (Objects.nonNull(items)) {
            for (Item it : items) {
                if (Objects.nonNull(it)) {
                    cnt++;
                }
            }
        }
        if (Objects.nonNull(storyboardId) || Objects.nonNull(recordId)) {
            cnt++;
        }
        return cnt;
    }

    @Data
    public static class Item {
        private Long storyboardId;

        private Long recordId;

        public Item() {}

        public Item(Long storyboardId, Long recordId) {
            this.storyboardId = storyboardId;
            this.recordId = recordId;
        }
    }
}
