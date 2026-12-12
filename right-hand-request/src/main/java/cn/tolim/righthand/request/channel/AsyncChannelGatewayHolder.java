package cn.tolim.righthand.request.channel;

import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.channel.AsyncChannelGateway;
import cn.tolim.righthand.domain.channel.ChannelModelSettings;
import cn.tolim.righthand.domain.channel.ChannelSettingsRepository;
import cn.tolim.righthand.plugin.cuckoo4j.Cuckoo4jAssembly;
import cn.tolim.righthand.plugin.llm.SecretResolver;

import java.nio.file.Path;
import java.util.List;

public final class AsyncChannelGatewayHolder {

    private final ChannelSettingsRepository settingsRepository;
    private final SecretResolver secretResolver;
    private final Path workDirectory;
    private volatile AsyncChannelGateway gateway;

    public AsyncChannelGatewayHolder(ChannelSettingsRepository settingsRepository, SecretResolver secretResolver,
                                     Path workDirectory) {
        this.settingsRepository = Validate.notNull(settingsRepository, "settingsRepository");
        this.secretResolver = Validate.notNull(secretResolver, "secretResolver");
        this.workDirectory = Validate.notNull(workDirectory, "workDirectory").toAbsolutePath().normalize();
    }

    public AsyncChannelGateway gateway() {
        AsyncChannelGateway current = gateway;
        if (current != null) {
            return current;
        }
        return rebuild();
    }

    public void refresh() {
        gateway = null;
    }

    private synchronized AsyncChannelGateway rebuild() {
        AsyncChannelGateway current = gateway;
        if (current == null) {
            current = load();
            gateway = current;
        }
        return current;
    }

    private AsyncChannelGateway load() {
        List<ChannelModelSettings> settings = List.copyOf(settingsRepository.findEnabledModels());
        return Cuckoo4jAssembly.asyncGateway(MediaChannelConfigs.from(settings, secretResolver), workDirectory);
    }
}
