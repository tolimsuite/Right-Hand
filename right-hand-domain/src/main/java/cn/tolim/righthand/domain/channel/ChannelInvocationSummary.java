package cn.tolim.righthand.domain.channel;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;

public record ChannelInvocationSummary(String channelName, String modelId, long invocations, long successes,
                                       long failures, long averageLatencyMs, Instant lastSuccessAt,
                                       Instant lastFailureAt) {

    public ChannelInvocationSummary {
        Validate.notBlank(channelName, "channelName");
        Validate.notBlank(modelId, "modelId");
        Validate.range(invocations, "invocations", 0, Long.MAX_VALUE);
        Validate.range(successes, "successes", 0, Long.MAX_VALUE);
        Validate.range(failures, "failures", 0, Long.MAX_VALUE);
        Validate.isTrue(successes + failures == invocations, CommunalErrorCode.INVALID_ARGUMENT, "invocations");
        Validate.range(averageLatencyMs, "averageLatencyMs", 0, Long.MAX_VALUE);
    }

    public double successRate() {
        return invocations == 0 ? 0.0 : Math.round((double) successes / invocations * 10_000d) / 10_000d;
    }
}
