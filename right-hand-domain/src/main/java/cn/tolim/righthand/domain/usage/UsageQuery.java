package cn.tolim.righthand.domain.usage;

import cn.tolim.righthand.communal.id.Id;

import java.time.Instant;
import java.util.List;

public interface UsageQuery {

    UsageSummary summary(Id walletId, Instant fromInclusive, Instant toExclusive);

    List<DailyTaskCount> dailyTaskCounts(Instant fromInclusive, Instant toExclusive);

    long spentMinor(Id walletId, Instant fromInclusive, Instant toExclusive);
}
