package cn.tolim.righthand.plugin.cuckoo4j;

import cn.tolim.cuckoo4j.contract.capability.AspectRatio;
import cn.tolim.cuckoo4j.contract.capability.AudioCapability;
import cn.tolim.cuckoo4j.contract.capability.CostProfile;
import cn.tolim.cuckoo4j.contract.capability.CostUnit;
import cn.tolim.cuckoo4j.contract.capability.DistanceMetric;
import cn.tolim.cuckoo4j.contract.capability.DurationRange;
import cn.tolim.cuckoo4j.contract.capability.ImageCapability;
import cn.tolim.cuckoo4j.contract.capability.ModelCapabilities;
import cn.tolim.cuckoo4j.contract.capability.ModalityCapability;
import cn.tolim.cuckoo4j.contract.capability.Resolution;
import cn.tolim.cuckoo4j.contract.capability.VectorCapability;
import cn.tolim.cuckoo4j.contract.capability.VideoCapability;
import cn.tolim.cuckoo4j.contract.provider.MediaProvider;
import cn.tolim.cuckoo4j.core.Cuckoo4j;
import cn.tolim.cuckoo4j.core.registry.DefaultProviderRegistry;
import cn.tolim.cuckoo4j.provider.OpenAiCompatibleConfig;
import cn.tolim.cuckoo4j.provider.OpenAiCompatibleProvider;
import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.channel.AsyncChannelGateway;
import cn.tolim.righthand.domain.channel.ChannelGateway;
import cn.tolim.righthand.plugin.ChannelGatewayRouter;
import cn.tolim.righthand.plugin.PluginErrorCode;
import cn.tolim.righthand.plugin.llm.LlmChannelGateway;
import cn.tolim.righthand.plugin.llm.LlmChatClient;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public final class Cuckoo4jAssembly {

    private static final String DEFAULT_PRICE_CURRENCY = "USD";

    private Cuckoo4jAssembly() {
    }

    public static ChannelGatewayRouter assemble(List<MediaModelConfig> media,
                                                Map<String, LlmChatClient> llmClientsByChannel,
                                                Path workDirectory) {
        Validate.notNull(media, "media");
        Validate.notNull(llmClientsByChannel, "llmClientsByChannel");
        Path workDir = Validate.notNull(workDirectory, "workDirectory");
        List<ChannelGateway> gateways = new ArrayList<>();
        if (!media.isEmpty()) {
            Cuckoo4j cuckoo = build(media, workDir);
            gateways.add(new Cuckoo4jChannelGateway(cuckoo));
            gateways.add(new Cuckoo4jEmbeddingGateway(cuckoo));
        }
        if (!llmClientsByChannel.isEmpty()) {
            gateways.add(new LlmChannelGateway(llmClientsByChannel));
        }
        return new ChannelGatewayRouter(gateways);
    }

    public static AsyncChannelGateway asyncGateway(List<MediaModelConfig> media, Path workDirectory) {
        Validate.notNull(media, "media");
        Path workDir = Validate.notNull(workDirectory, "workDirectory");
        return new Cuckoo4jAsyncChannelGateway(build(media, workDir).registry());
    }

    private static Cuckoo4j build(List<MediaModelConfig> media, Path workDirectory) {
        Map<String, List<MediaModelConfig>> byChannel = media.stream()
                .collect(Collectors.groupingBy(MediaModelConfig::channelName, LinkedHashMap::new,
                        Collectors.toList()));
        List<MediaProvider> providers = byChannel.entrySet().stream()
                .map(entry -> provider(entry.getKey(), entry.getValue(), workDirectory))
                .toList();
        DefaultProviderRegistry registry = new DefaultProviderRegistry(providers);
        return Cuckoo4j.builder()
                .providers(registry.providers().toArray(MediaProvider[]::new))
                .workDirectory(workDirectory)
                .build();
    }

    private static MediaProvider provider(String channelName, List<MediaModelConfig> models, Path workDirectory) {
        try {
            OpenAiCompatibleConfig config = OpenAiCompatibleConfig.builder()
                    .providerId(channelName)
                    .displayName(channelName)
                    .baseUrl(baseUrl(channelName, models))
                    .apiKey(apiKey(channelName, models))
                    .models(models.stream().map(model -> modelCapabilities(channelName, model)).toList())
                    .outputDirectory(workDirectory.resolve(channelName))
                    .build();
            return new OpenAiCompatibleProvider(config);
        } catch (IllegalArgumentException exception) {
            throw new BizException(PluginErrorCode.INVALID_OPTION, exception, channelName);
        }
    }

    private static String baseUrl(String channelName, List<MediaModelConfig> models) {
        String baseUrl = models.getFirst().baseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new BizException(PluginErrorCode.INVALID_OPTION, channelName);
        }
        if (models.stream().anyMatch(model -> !baseUrl.equals(model.baseUrl()))) {
            throw new BizException(PluginErrorCode.INVALID_OPTION, channelName);
        }
        return baseUrl;
    }

    private static String apiKey(String channelName, List<MediaModelConfig> models) {
        // The OpenAI-compatible adapter refuses a configuration without a credential.
        return models.stream()
                .map(MediaModelConfig::apiKey)
                .filter(key -> key != null && !key.isBlank())
                .findFirst()
                .orElseThrow(() -> new BizException(PluginErrorCode.INVALID_OPTION, channelName));
    }

    private static ModelCapabilities modelCapabilities(String channelName, MediaModelConfig model) {
        return ModelCapabilities.of(channelName, model.modelId(), model.modelId(),
                List.of(profile(model.capability())), costProfile(model), Map.of());
    }

    private static ModalityCapability profile(ChannelCapability capability) {
        return switch (capability) {
            case IMAGE -> ImageCapability.standard(Set.of(AspectRatio.SQUARE), Resolution.HD_720, 4, 0,
                    Set.of(ImageCapability.Feature.TEXT_TO_IMAGE));
            case VIDEO -> VideoCapability.standard(DurationRange.ofSeconds(4, 15),
                    Set.of(AspectRatio.WIDESCREEN_16_9), Set.of(Resolution.HD_720, Resolution.FHD_1080),
                    Set.of(VideoCapability.Feature.TEXT_TO_VIDEO), 2, 0, Duration.ofSeconds(5));
            case AUDIO -> AudioCapability.standard(DurationRange.ofSeconds(1, 300),
                    Set.of(16000, 22050, 24000, 32000, 44100, 48000), 1,
                    Set.of("mp3", "wav", "opus", "aac", "flac"),
                    Set.of(AudioCapability.Feature.TEXT_TO_SPEECH, AudioCapability.Feature.SPEED_CONTROL), 4096);
            case EMBEDDING -> VectorCapability.standard(Set.of(1536), Set.of(DistanceMetric.COSINE), 16, 8192,
                    Set.of(VectorCapability.Feature.TEXT));
            default -> throw new BizException(PluginErrorCode.INVALID_OPTION, capability.code());
        };
    }

    private static CostProfile costProfile(MediaModelConfig model) {
        if (model.priceCurrency() == null) {
            return CostProfile.free(DEFAULT_PRICE_CURRENCY);
        }
        return CostProfile.of(model.priceCurrency(), costRates(model.priceRates()));
    }

    private static Map<CostUnit, BigDecimal> costRates(Map<String, BigDecimal> priceRates) {
        Map<CostUnit, BigDecimal> rates = new EnumMap<>(CostUnit.class);
        priceRates.forEach((unit, rate) -> rates.put(costUnit(unit), rate));
        return rates;
    }

    private static CostUnit costUnit(String unit) {
        try {
            return CostUnit.valueOf(unit.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new BizException(PluginErrorCode.INVALID_OPTION, exception, unit);
        }
    }
}
