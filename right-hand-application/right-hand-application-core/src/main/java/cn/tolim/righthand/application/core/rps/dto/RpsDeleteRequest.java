package cn.tolim.righthand.application.core.rps.dto;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import lombok.Data;

@Data
public class RpsDeleteRequest {

    private Long id;

    private Long formId;

    private List<Long> ids;

    public List<Long> effectiveIds() {
        LinkedHashSet<Long> merged = new LinkedHashSet<>();
        if (Objects.nonNull(ids)) {
            for (Long one : ids) {
                if (Objects.nonNull(one)) {
                    merged.add(one);
                }
            }
        }
        if (Objects.nonNull(id)) {
            merged.add(id);
        }
        return new ArrayList<>(merged);
    }

    public boolean hasAnyId() {
        return !effectiveIds().isEmpty();
    }

    public boolean isBatchMode() {
        return Objects.nonNull(ids) && !ids.isEmpty();
    }

    public int rawIdCount() {
        int cnt = 0;
        if (Objects.nonNull(ids)) {
            cnt += ids.size();
        }
        if (Objects.nonNull(id)) {
            cnt++;
        }
        return cnt;
    }
}
