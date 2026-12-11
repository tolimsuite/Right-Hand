package cn.tolim.righthand.request.channel;

import cn.tolim.righthand.domain.channel.ChannelModelSettings;
import cn.tolim.righthand.domain.channel.ChannelSettingsRepository;

import java.util.List;

public final class RecordingChannelSettingsRepository implements ChannelSettingsRepository {

    private List<ChannelModelSettings> settings = List.of();
    private int reads;

    public void setSettings(List<ChannelModelSettings> settings) {
        this.settings = List.copyOf(settings);
    }

    public int reads() {
        return reads;
    }

    @Override
    public List<ChannelModelSettings> findEnabledModels() {
        reads++;
        return settings;
    }
}
