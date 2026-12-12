package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.domain.task.TaskStatusSummary;

public record TaskSummaryView(long pending, long running, long retrying, long succeeded, long failed,
                              long cancelled, long total) {

    public static TaskSummaryView of(TaskStatusSummary summary) {
        return new TaskSummaryView(summary.pending(), summary.running(), summary.retrying(), summary.succeeded(),
                summary.failed(), summary.cancelled(), summary.total());
    }
}
