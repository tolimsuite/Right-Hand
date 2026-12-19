package cn.tolim.righthand.application.core.common.vo;

import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class BatchOperationResultVO {
    private Integer total;

    private Integer successCount;

    private Integer failCount;

    private List<Long> successIds = new ArrayList<>();

    private List<FailItem> failures = new ArrayList<>();

    public void addSuccess(Long id) {
        this.successIds.add(id);
    }

    public void addFailure(Long id, String reason) {
        this.failures.add(new FailItem(id, reason));
    }

    public BatchOperationResultVO summarize() {
        this.successCount = this.successIds.size();
        this.failCount = this.failures.size();
        this.total = this.successCount + this.failCount;
        return this;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FailItem {
        private Long id;

        private String reason;
    }
}
