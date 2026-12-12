package cn.tolim.righthand.domain.channel;

import java.time.Instant;
import java.util.List;

public interface ChannelInvocationRepository {

    void record(ChannelInvocation invocation);

    List<ChannelInvocationSummary> channelSummary(Instant since);

    List<ChannelInvocationUsage> capabilityUsage(Instant since);
}
