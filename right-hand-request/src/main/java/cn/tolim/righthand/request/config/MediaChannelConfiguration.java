package cn.tolim.righthand.request.config;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.security.AesGcmCipher;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.billing.BillingGateway;
import cn.tolim.righthand.domain.channel.AsyncChannelGateway;
import cn.tolim.righthand.domain.channel.ChannelConfigurationRepository;
import cn.tolim.righthand.domain.channel.ChannelInvocationRepository;
import cn.tolim.righthand.domain.channel.ChannelRepository;
import cn.tolim.righthand.domain.channel.ChannelSettingsRepository;
import cn.tolim.righthand.domain.channel.ChannelModelSettings;
import cn.tolim.righthand.domain.memory.MemoryKernelGateway;
import cn.tolim.righthand.domain.sse.TaskProgressPublisher;
import cn.tolim.righthand.domain.task.AgentGateway;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.plugin.channel.ChannelAdminService;
import cn.tolim.righthand.plugin.cuckoo4j.Cuckoo4jAssembly;
import cn.tolim.righthand.plugin.cuckoo4j.MediaModelConfig;
import cn.tolim.righthand.plugin.llm.SecretResolver;
import cn.tolim.righthand.task.media.MediaCancellingAgentGateway;
import cn.tolim.righthand.task.media.ProviderPollingService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.annotation.Primary;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;

@Configuration(proxyBeanMethods = false)
public class MediaChannelConfiguration {

    @Bean
    @Lazy
    public AsyncChannelGateway mediaAsyncChannelGateway(
            ChannelSettingsRepository settingsRepository,
            SecretResolver secretResolver,
            @Value("${right-hand.channel.work-dir:./data/channels}") String workDirectory) {
        return Cuckoo4jAssembly.asyncGateway(mediaConfigs(settingsRepository.findEnabledModels(), secretResolver),
                Path.of(workDirectory));
    }

    @Bean
    public ProviderPollingService providerPollingService(
            TaskRepository taskRepository,
            ChannelRepository channelRepository,
            @Lazy AsyncChannelGateway mediaAsyncChannelGateway,
            ChannelInvocationRepository channelInvocationRepository,
            AssetRepository assetRepository,
            BillingGateway billingGateway,
            TaskProgressPublisher progressPublisher,
            MemoryKernelGateway memoryKernelGateway,
            @Value("${right-hand.worker.max-attempts:5}") int maxAttempts,
            @Value("${right-hand.media.provider-timeout:30m}") Duration providerTimeout) {
        return new ProviderPollingService(taskRepository, channelRepository, mediaAsyncChannelGateway,
                channelInvocationRepository, assetRepository, billingGateway, progressPublisher, memoryKernelGateway,
                Clock.systemUTC(), maxAttempts, providerTimeout);
    }

    @Bean
    @Primary
    public AgentGateway mediaCancellingAgentGateway(@Qualifier("agentGateway") AgentGateway agentGateway,
                                                    TaskRepository taskRepository,
                                                    ProviderPollingService providerPollingService) {
        return new MediaCancellingAgentGateway(agentGateway, taskRepository, providerPollingService);
    }

    @Bean
    public ChannelAdminService channelAdminService(ChannelConfigurationRepository channelConfigurationRepository,
                                                   @Value("${right-hand.channel.secret-key:}") String secretKey) {
        return new ChannelAdminService(channelConfigurationRepository, cipher(secretKey));
    }

    private static List<MediaModelConfig> mediaConfigs(List<ChannelModelSettings> settings,
                                                       SecretResolver secretResolver) {
        return settings.stream()
                .filter(setting -> setting.capability() != ChannelCapability.LLM)
                .map(setting -> new MediaModelConfig(setting.channelName(), setting.modelId(), setting.capability(),
                        setting.baseUrl(), secretResolver.resolve(setting.apiKeyCiphertext()), null, Map.of()))
                .toList();
    }

    private static AesGcmCipher cipher(String secretKey) {
        if (secretKey == null || secretKey.isBlank()) {
            return null;
        }
        try {
            return new AesGcmCipher(Base64.getDecoder().decode(secretKey));
        } catch (IllegalArgumentException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, "channelSecretKey");
        }
    }
}
