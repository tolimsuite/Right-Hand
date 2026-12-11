package cn.tolim.righthand.request.api;

import cn.tolim.righthand.domain.usage.DailyTaskCount;

public record DailyUsageItemView(String date, long tasks, long succeeded, long failed, long cancelled, long retrying,
                                 long mediaTasks) {

    public static DailyUsageItemView of(DailyTaskCount count) {
        return new DailyUsageItemView(count.date().toString(), count.tasks(), count.succeeded(), count.failed(),
                count.cancelled(), count.retrying(), count.mediaTasks());
    }
}
