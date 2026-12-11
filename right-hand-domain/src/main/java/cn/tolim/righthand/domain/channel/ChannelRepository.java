package cn.tolim.righthand.domain.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.id.Id;

import java.util.List;
import java.util.Optional;

public interface ChannelRepository {

    Optional<Channel> findById(Id channelId);

    List<Channel> findByCapability(ChannelCapability capability);

    void save(Channel channel);
}
