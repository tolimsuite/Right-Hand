package cn.tolim.righthand.domain.channel;

import cn.tolim.righthand.communal.id.Id;

import java.util.List;
import java.util.Optional;

public interface ChannelConfigurationRepository {

    List<ChannelConfiguration> list();

    Optional<ChannelConfiguration> find(Id channelId);

    Optional<ChannelConfiguration> findByName(String name);

    void save(ChannelConfiguration channel);

    void delete(Id channelId);
}
