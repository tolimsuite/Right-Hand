package cn.tolim.righthand.request.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.domain.channel.ChannelModelSettings;
import cn.tolim.righthand.plugin.cuckoo4j.MediaModelConfig;
import cn.tolim.righthand.plugin.llm.SecretResolver;

import java.util.List;
import java.util.Map;

public final class MediaChannelConfigs {

    private MediaChannelConfigs() {
    }

    public static List<MediaModelConfig> from(List<ChannelModelSettings> settings, SecretResolver secretResolver) {
        return settings.stream()
                .filter(setting -> setting.capability() != ChannelCapability.LLM)
                .map(setting -> new MediaModelConfig(setting.channelName(), setting.modelId(), setting.capability(),
                        setting.baseUrl(), secretResolver.resolve(setting.apiKeyCiphertext()), null, Map.of()))
                .toList();
    }
}
