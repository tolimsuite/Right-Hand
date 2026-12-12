package cn.tolim.righthand.task.media;

import cn.tolim.righthand.domain.channel.ChannelInvocation;
import cn.tolim.righthand.domain.channel.ChannelInvocationRepository;
import cn.tolim.righthand.domain.channel.ChannelInvocationSummary;
import cn.tolim.righthand.domain.channel.ChannelInvocationUsage;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public final class RecordingChannelInvocationRepository implements ChannelInvocationRepository {

    private final List<ChannelInvocation> recorded = new ArrayList<>();
    private RuntimeException failure;

    public void failWith(RuntimeException failure) {
        this.failure = failure;
    }

    public List<ChannelInvocation> recorded() {
        return recorded;
    }

    @Override
    public void record(ChannelInvocation invocation) {
        if (failure != null) {
            throw failure;
        }
        recorded.add(invocation);
    }

    @Override
    public List<ChannelInvocationSummary> channelSummary(Instant since) {
        throw new AssertionError("channelSummary must not be called");
    }

    @Override
    public List<ChannelInvocationUsage> capabilityUsage(Instant since) {
        throw new AssertionError("capabilityUsage must not be called");
    }
}
