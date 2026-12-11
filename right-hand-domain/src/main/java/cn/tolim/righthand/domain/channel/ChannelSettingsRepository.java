package cn.tolim.righthand.domain.channel;

import java.util.List;

public interface ChannelSettingsRepository {

    List<ChannelModelSettings> findEnabledModels();
}
