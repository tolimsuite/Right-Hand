package cn.tolim.righthand.domain.usage;

import cn.tolim.righthand.communal.validation.Validate;

import java.time.LocalDate;

public record DailyTaskCount(LocalDate date, long tasks, long succeeded, long failed, long cancelled, long retrying,
                             long mediaTasks) {

    public DailyTaskCount {
        Validate.notNull(date, "date");
        Validate.range(tasks, "tasks", 0, Long.MAX_VALUE);
        Validate.range(succeeded, "succeeded", 0, Long.MAX_VALUE);
        Validate.range(failed, "failed", 0, Long.MAX_VALUE);
        Validate.range(cancelled, "cancelled", 0, Long.MAX_VALUE);
        Validate.range(retrying, "retrying", 0, Long.MAX_VALUE);
        Validate.range(mediaTasks, "mediaTasks", 0, Long.MAX_VALUE);
    }
}
