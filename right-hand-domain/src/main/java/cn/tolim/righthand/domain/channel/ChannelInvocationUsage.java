package cn.tolim.righthand.domain.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

public record ChannelInvocationUsage(String channelName, ChannelCapability capability, long invocations,
                                     long successes, long failures, long averageLatencyMs) {

    public ChannelInvocationUsage {
        Validate.notBlank(channelName, "channelName");
        Validate.notNull(capability, "capability");
        Validate.range(invocations, "invocations", 0, Long.MAX_VALUE);
        Validate.range(successes, "successes", 0, Long.MAX_VALUE);
        Validate.range(failures, "failures", 0, Long.MAX_VALUE);
        Validate.isTrue(successes + failures == invocations, CommunalErrorCode.INVALID_ARGUMENT, "invocations");
        Validate.range(averageLatencyMs, "averageLatencyMs", 0, Long.MAX_VALUE);
    }
}
