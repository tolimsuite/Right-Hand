package cn.tolim.righthand.ops;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.usage.DailyTaskCount;
import cn.tolim.righthand.domain.usage.UsageQuery;
import cn.tolim.righthand.domain.usage.UsageSummary;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class UsageService {

    static final Duration DEFAULT_WINDOW = Duration.ofDays(30);

    private final UsageQuery usageQuery;
    private final Id walletId;
    private final Clock clock;

    public UsageService(UsageQuery usageQuery, Id walletId, Clock clock) {
        this.usageQuery = Validate.notNull(usageQuery, "usageQuery");
        this.walletId = Validate.notNull(walletId, "walletId");
        this.clock = Validate.notNull(clock, "clock");
    }

    public UsageSummary summary(Instant from, Instant to) {
        UsageWindow window = window(from, to);
        return usageQuery.summary(walletId, window.fromInclusive(), window.toExclusive());
    }

    public List<DailyTaskCount> dailyTaskCounts(Instant from, Instant to) {
        UsageWindow window = window(from, to);
        Map<LocalDate, DailyTaskCount> found = new HashMap<>();
        for (DailyTaskCount count : usageQuery.dailyTaskCounts(window.fromInclusive(), window.toExclusive())) {
            found.put(count.date(), count);
        }
        List<LocalDate> days = window.utcDays();
        List<DailyTaskCount> series = new ArrayList<>(days.size());
        for (LocalDate day : days) {
            series.add(found.getOrDefault(day, new DailyTaskCount(day, 0, 0, 0, 0, 0, 0)));
        }
        return List.copyOf(series);
    }

    private UsageWindow window(Instant from, Instant to) {
        Instant end = to == null ? clock.instant() : to;
        Instant start = from == null ? end.minus(DEFAULT_WINDOW) : from;
        return new UsageWindow(start, end);
    }
}
