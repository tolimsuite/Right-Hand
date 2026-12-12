package cn.tolim.righthand.domain.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;
import java.util.regex.Pattern;

public record ChannelInvocation(Id invocationId, String channelName, String modelId, ChannelCapability capability,
                                Id taskId, boolean success, long latencyMs, String errorCode, Instant createdAt) {

    private static final Pattern ERROR_CODE = Pattern.compile("^[A-Z][A-Z0-9_]*$");

    public ChannelInvocation {
        Validate.notNull(invocationId, "invocationId");
        Validate.notBlank(channelName, "channelName");
        Validate.notBlank(modelId, "modelId");
        Validate.notNull(capability, "capability");
        Validate.notNull(taskId, "taskId");
        Validate.range(latencyMs, "latencyMs", 0, Long.MAX_VALUE);
        if (success) {
            Validate.isTrue(errorCode == null, CommunalErrorCode.INVALID_ARGUMENT, "errorCode");
        } else {
            Validate.matches(errorCode, "errorCode", ERROR_CODE);
        }
        Validate.notNull(createdAt, "createdAt");
    }
}
