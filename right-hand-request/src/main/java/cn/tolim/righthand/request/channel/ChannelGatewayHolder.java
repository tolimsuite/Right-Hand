package cn.tolim.righthand.request.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.channel.ChannelModel;
import cn.tolim.righthand.domain.channel.ChannelModelSettings;
import cn.tolim.righthand.domain.channel.ChannelSettingsRepository;
import cn.tolim.righthand.plugin.ChannelGatewayRouter;
import cn.tolim.righthand.plugin.cuckoo4j.Cuckoo4jAssembly;
import cn.tolim.righthand.plugin.cuckoo4j.MediaModelConfig;
import cn.tolim.righthand.plugin.llm.LlmChannelAssembly;
import cn.tolim.righthand.plugin.llm.LlmChatClient;
import cn.tolim.righthand.plugin.llm.LlmModelConfig;
import cn.tolim.righthand.plugin.llm.SecretResolver;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ChannelGatewayHolder {

    private final ChannelSettingsRepository settingsRepository;
    private final SecretResolver secretResolver;
    private final Path workDirectory;
    private volatile Snapshot snapshot;

    public ChannelGatewayHolder(ChannelSettingsRepository settingsRepository, SecretResolver secretResolver,
                                Path workDirectory) {
        this.settingsRepository = Validate.notNull(settingsRepository, "settingsRepository");
        this.secretResolver = Validate.notNull(secretResolver, "secretResolver");
        this.workDirectory = Validate.notNull(workDirectory, "workDirectory").toAbsolutePath().normalize();
    }

    public ChannelGatewayRouter router() {
        Snapshot current = snapshot;
        if (current != null) {
            return current.router();
        }
        return rebuild().router();
    }

    public void refresh() {
        snapshot = null;
    }

    public Map<String, List<ChannelModel>> capabilities() {
        Snapshot current = snapshot;
        return current == null ? summarize(settingsRepository.findEnabledModels()) : current.capabilities();
    }

    private synchronized Snapshot rebuild() {
        Snapshot current = snapshot;
        if (current == null) {
            current = load();
            snapshot = current;
        }
        return current;
    }

    private Snapshot load() {
        List<ChannelModelSettings> settings = List.copyOf(settingsRepository.findEnabledModels());
        Map<String, LlmChatClient> llmClients = LlmChannelAssembly.assembleByChannelName(
                llmConfigs(settings), secretResolver);
        ChannelGatewayRouter router = Cuckoo4jAssembly.assemble(mediaConfigs(settings), llmClients, workDirectory);
        return new Snapshot(router, summarize(settings));
    }

    private static List<LlmModelConfig> llmConfigs(List<ChannelModelSettings> settings) {
        return settings.stream()
                .filter(setting -> setting.capability() == ChannelCapability.LLM)
                .map(setting -> new LlmModelConfig(setting.channelName(), setting.modelId(), setting.baseUrl(),
                        setting.apiKeyCiphertext()))
                .toList();
    }

    private List<MediaModelConfig> mediaConfigs(List<ChannelModelSettings> settings) {
        return settings.stream()
                .filter(setting -> setting.capability() != ChannelCapability.LLM)
                .map(setting -> new MediaModelConfig(setting.channelName(), setting.modelId(), setting.capability(),
                        setting.baseUrl(), secretResolver.resolve(setting.apiKeyCiphertext()), null, Map.of()))
                .toList();
    }

    private static Map<String, List<ChannelModel>> summarize(List<ChannelModelSettings> settings) {
        Map<String, List<ChannelModel>> summary = new LinkedHashMap<>();
        for (ChannelModelSettings setting : settings) {
            summary.computeIfAbsent(setting.channelName(), name -> new ArrayList<>())
                    .add(new ChannelModel(setting.modelId(), setting.capability()));
        }
        summary.replaceAll((channelName, models) -> List.copyOf(models));
        return Collections.unmodifiableMap(summary);
    }

    private record Snapshot(ChannelGatewayRouter router, Map<String, List<ChannelModel>> capabilities) {
    }
}
