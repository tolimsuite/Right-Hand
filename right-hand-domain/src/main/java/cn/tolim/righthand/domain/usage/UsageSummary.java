package cn.tolim.righthand.domain.usage;

import cn.tolim.righthand.communal.validation.Validate;

public record UsageSummary(long tasks, long succeeded, long failed, long cancelled, long retrying, long mediaTasks,
                           long creditsReservedMinor, long creditsSettledMinor, long creditsReleasedMinor) {

    public UsageSummary {
        Validate.range(tasks, "tasks", 0, Long.MAX_VALUE);
        Validate.range(succeeded, "succeeded", 0, Long.MAX_VALUE);
        Validate.range(failed, "failed", 0, Long.MAX_VALUE);
        Validate.range(cancelled, "cancelled", 0, Long.MAX_VALUE);
        Validate.range(retrying, "retrying", 0, Long.MAX_VALUE);
        Validate.range(mediaTasks, "mediaTasks", 0, Long.MAX_VALUE);
        Validate.range(creditsReservedMinor, "creditsReservedMinor", 0, Long.MAX_VALUE);
        Validate.range(creditsSettledMinor, "creditsSettledMinor", 0, Long.MAX_VALUE);
        Validate.range(creditsReleasedMinor, "creditsReleasedMinor", 0, Long.MAX_VALUE);
    }
}
