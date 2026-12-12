package cn.tolim.righthand.domain.channel;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.util.HashSet;
import java.util.List;

public record ChannelConfiguration(Id channelId, String name, boolean enabled,
                                   List<ChannelModelConfiguration> models) {

    public ChannelConfiguration {
        Validate.notNull(channelId, "channelId");
        Validate.notBlank(name, "name");
        models = List.copyOf(Validate.notNull(models, "models"));
        Validate.isTrue(!models.isEmpty(), CommunalErrorCode.INVALID_ARGUMENT, "models");
        if (new HashSet<>(models.stream().map(ChannelModelConfiguration::modelId).toList()).size() != models.size()) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, "modelId");
        }
    }
}
