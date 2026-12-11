package cn.tolim.righthand.domain.task;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

public record TaskStatusSummary(long pending, long running, long retrying, long succeeded, long failed,
                                long cancelled, long total) {

    public TaskStatusSummary {
        Validate.range(pending, "pending", 0, Long.MAX_VALUE);
        Validate.range(running, "running", 0, Long.MAX_VALUE);
        Validate.range(retrying, "retrying", 0, Long.MAX_VALUE);
        Validate.range(succeeded, "succeeded", 0, Long.MAX_VALUE);
        Validate.range(failed, "failed", 0, Long.MAX_VALUE);
        Validate.range(cancelled, "cancelled", 0, Long.MAX_VALUE);
        Validate.range(total, "total", 0, Long.MAX_VALUE);
        Validate.isTrue(total == pending + running + retrying + succeeded + failed + cancelled,
                CommunalErrorCode.INVALID_ARGUMENT, "total");
    }
}
