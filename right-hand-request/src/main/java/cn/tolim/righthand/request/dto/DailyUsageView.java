package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.domain.usage.DailyTaskCount;

import java.util.List;

public record DailyUsageView(List<DailyUsageItemView> days) {

    public static DailyUsageView of(List<DailyTaskCount> counts) {
        return new DailyUsageView(counts.stream().map(DailyUsageItemView::of).toList());
    }
}
