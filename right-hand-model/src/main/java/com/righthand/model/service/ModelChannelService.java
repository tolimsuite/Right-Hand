package com.righthand.model.service;

import com.righthand.communal.page.PageResult;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelChannelEntity;
import com.righthand.model.infrastructure.persistence.ModelChannelRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import com.righthand.model.infrastructure.persistence.ModelSettingEntity;
import com.righthand.model.infrastructure.persistence.ModelSettingRepository;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class ModelChannelService {
    private static final String ROUTING_SETTING_KEY = "model-routing.default-strategy";
    private static final Set<String> STRATEGIES = Set.of("PRIORITY", "WEIGHTED");

    private final ModelChannelRepository channelRepository;
    private final AiModelRepository modelRepository;
    private final ModelProviderRepository providerRepository;
    private final ModelSettingRepository settingRepository;
    private final Clock clock;

    public ModelChannelService(
            ModelChannelRepository channelRepository,
            AiModelRepository modelRepository,
            ModelProviderRepository providerRepository,
            ModelSettingRepository settingRepository,
            Clock clock) {
        this.channelRepository = channelRepository;
        this.modelRepository = modelRepository;
        this.providerRepository = providerRepository;
        this.settingRepository = settingRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResult<ChannelView> listChannels(Long modelId, Long providerId, Boolean enabled, int page, int size) {
        PageRequest pageRequest = ModelPaging.of(page, size);
        Specification<ModelChannelEntity> spec = (root, query, cb) -> cb.conjunction();
        if (modelId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("modelId"), modelId));
        }
        if (providerId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("providerId"), providerId));
        }
        if (enabled != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("enabled"), enabled));
        }
        Page<ModelChannelEntity> result = channelRepository.findAll(spec, pageRequest);
        return new PageResult<>(result.stream().map(this::toView).toList(), page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public ChannelView getChannel(long channelId) {
        return toView(requireChannel(channelId));
    }

    @Transactional
    public ChannelView createChannel(SaveChannelCommand command) {
        String name = requireText(command.name(), "INVALID_CHANNEL_NAME", "name is required.");
        if (channelRepository.existsByName(name)) {
            throw new ConflictException("MODEL_CHANNEL_NAME_CONFLICT", "A channel with this name already exists.");
        }
        ModelProviderEntity provider = requireProvider(command.providerId());
        AiModelEntity model = requireModel(command.modelId());
        Instant now = clock.instant();
        ModelChannelEntity channel = new ModelChannelEntity();
        channel.setName(name);
        channel.setProviderId(provider.getId());
        channel.setModelId(model.getId());
        channel.setProtocol(StringUtils.hasText(command.protocol()) ? command.protocol().trim() : provider.getProtocol());
        channel.setPriority(command.priority() == null ? 0 : command.priority());
        channel.setWeight(normalizeWeight(command.weight()));
        channel.setEnabled(command.enabled() == null || command.enabled());
        channel.setStrategy(normalizeStrategy(command.strategy()));
        channel.setBaseUrlOverride(normalizeText(command.baseUrlOverride()));
        channel.setSelectionCount(0L);
        channel.setCreatedAt(now);
        channel.setUpdatedAt(now);
        return toView(channelRepository.save(channel));
    }

    @Transactional
    public ChannelView updateChannel(long channelId, SaveChannelCommand command) {
        ModelChannelEntity channel = requireChannel(channelId);
        String name = requireText(command.name(), "INVALID_CHANNEL_NAME", "name is required.");
        if (channelRepository.existsByNameAndIdNot(name, channelId)) {
            throw new ConflictException("MODEL_CHANNEL_NAME_CONFLICT", "A channel with this name already exists.");
        }
        ModelProviderEntity provider = requireProvider(command.providerId());
        AiModelEntity model = requireModel(command.modelId());
        channel.setName(name);
        channel.setProviderId(provider.getId());
        channel.setModelId(model.getId());
        channel.setProtocol(StringUtils.hasText(command.protocol()) ? command.protocol().trim() : provider.getProtocol());
        channel.setPriority(command.priority() == null ? channel.getPriority() : command.priority());
        channel.setWeight(normalizeWeight(command.weight()));
        channel.setEnabled(command.enabled() == null || command.enabled());
        channel.setStrategy(normalizeStrategy(command.strategy()));
        channel.setBaseUrlOverride(normalizeText(command.baseUrlOverride()));
        channel.setUpdatedAt(clock.instant());
        return toView(channelRepository.save(channel));
    }

    @Transactional
    public ChannelView changeChannelStatus(long channelId, boolean enabled) {
        ModelChannelEntity channel = requireChannel(channelId);
        channel.setEnabled(enabled);
        channel.setUpdatedAt(clock.instant());
        return toView(channelRepository.save(channel));
    }

    @Transactional
    public void deleteChannel(long channelId) {
        channelRepository.delete(requireChannel(channelId));
    }

    @Transactional(readOnly = true)
    public RoutingSettingsView getRoutingSettings() {
        String strategy = settingRepository.findBySettingKey(ROUTING_SETTING_KEY)
                .map(ModelSettingEntity::getSettingValue).filter(StringUtils::hasText).orElse("PRIORITY");
        return new RoutingSettingsView(strategy);
    }

    @Transactional
    public RoutingSettingsView saveRoutingSettings(String defaultStrategy) {
        String strategy = normalizeStrategy(defaultStrategy);
        ModelSettingEntity setting = settingRepository.findBySettingKey(ROUTING_SETTING_KEY)
                .orElseGet(() -> {
                    ModelSettingEntity created = new ModelSettingEntity();
                    created.setSettingKey(ROUTING_SETTING_KEY);
                    return created;
                });
        setting.setSettingValue(strategy);
        setting.setUpdatedAt(clock.instant());
        settingRepository.save(setting);
        return new RoutingSettingsView(strategy);
    }

    @Transactional
    public RouteResolutionView resolve(String modelCode) {
        if (!StringUtils.hasText(modelCode)) {
            throw new ValidationException("INVALID_MODEL_CODE", "modelCode is required.");
        }
        AiModelEntity model = modelRepository.findByModelCode(modelCode.trim())
                .orElseThrow(() -> new NotFoundException("MODEL_NOT_FOUND", "Model was not found."));
        RouteChoice route = resolveForModel(model);
        if (route == null) {
            ModelProviderEntity provider = providerRepository.findById(model.getProviderId())
                    .orElseThrow(() -> new NotFoundException("MODEL_PROVIDER_NOT_FOUND", "Model provider was not found."));
            return new RouteResolutionView(model.getId(), model.getModelCode(), null, provider.getId(),
                    provider.getCode(), provider.getDisplayName(), provider.getProtocol(), provider.getBaseUrl(),
                    provider.getApiKeyEnv(), "LEGACY", 0, 0);
        }
        ModelProviderEntity provider = route.provider();
        return new RouteResolutionView(model.getId(), model.getModelCode(), route.channelId(), provider.getId(),
                provider.getCode(), provider.getDisplayName(), route.protocol(), route.baseUrl(),
                provider.getApiKeyEnv(), route.strategy(), route.priority(), route.weight());
    }

    @Transactional
    public RouteChoice resolveForModel(AiModelEntity model) {
        List<ModelChannelEntity> candidates = channelRepository
                .findByModelIdAndEnabledTrueOrderByPriorityDescWeightDescIdAsc(model.getId());
        if (candidates.isEmpty()) {
            return null;
        }
        List<ModelChannelEntity> eligible = new ArrayList<>();
        for (ModelChannelEntity candidate : candidates) {
            if (providerRepository.findById(candidate.getProviderId()).filter(ModelProviderEntity::isEnabled).isPresent()) {
                eligible.add(candidate);
            }
        }
        if (eligible.isEmpty()) {
            return null;
        }
        String strategy = getRoutingSettings().defaultStrategy();
        int topPriority = eligible.get(0).getPriority();
        List<ModelChannelEntity> topGroup = eligible.stream().filter(c -> c.getPriority() == topPriority).toList();
        ModelChannelEntity chosen;
        if ("WEIGHTED".equals(strategy) && topGroup.size() > 1) {
            long totalWeight = 0;
            long totalCount = 0;
            for (ModelChannelEntity channel : topGroup) {
                totalWeight += Math.max(1, channel.getWeight());
                totalCount += channel.getSelectionCount();
            }
            long target = Math.floorMod(totalCount, totalWeight);
            long cursor = 0;
            chosen = topGroup.get(topGroup.size() - 1);
            for (ModelChannelEntity channel : topGroup) {
                cursor += Math.max(1, channel.getWeight());
                if (target < cursor) {
                    chosen = channel;
                    break;
                }
            }
        } else {
            chosen = topGroup.get(0);
        }
        chosen.setSelectionCount(chosen.getSelectionCount() + 1);
        channelRepository.save(chosen);
        ModelProviderEntity provider = providerRepository.findById(chosen.getProviderId())
                .orElseThrow(() -> new NotFoundException("MODEL_PROVIDER_NOT_FOUND", "Model provider was not found."));
        String protocol = StringUtils.hasText(chosen.getProtocol()) ? chosen.getProtocol() : provider.getProtocol();
        String baseUrl = StringUtils.hasText(chosen.getBaseUrlOverride()) ? chosen.getBaseUrlOverride() : provider.getBaseUrl();
        return new RouteChoice(provider, chosen.getId(), protocol, baseUrl, chosen.getStrategy(),
                chosen.getPriority(), chosen.getWeight());
    }

    private ModelChannelEntity requireChannel(long channelId) {
        return channelRepository.findById(channelId)
                .orElseThrow(() -> new NotFoundException("MODEL_CHANNEL_NOT_FOUND", "Model channel was not found."));
    }

    private ModelProviderEntity requireProvider(Long providerId) {
        if (providerId == null) {
            throw new ValidationException("INVALID_PROVIDER_ID", "providerId is required.");
        }
        return providerRepository.findById(providerId)
                .orElseThrow(() -> new NotFoundException("MODEL_PROVIDER_NOT_FOUND", "Model provider was not found."));
    }

    private AiModelEntity requireModel(Long modelId) {
        if (modelId == null) {
            throw new ValidationException("INVALID_MODEL_ID", "modelId is required.");
        }
        return modelRepository.findById(modelId)
                .orElseThrow(() -> new NotFoundException("MODEL_NOT_FOUND", "Model was not found."));
    }

    private ChannelView toView(ModelChannelEntity channel) {
        return new ChannelView(channel.getId(), channel.getName(), channel.getProviderId(), channel.getModelId(),
                channel.getProtocol(), channel.getPriority(), channel.getWeight(), channel.isEnabled(),
                channel.getStrategy(), channel.getBaseUrlOverride(), channel.getSelectionCount(),
                channel.getCreatedAt(), channel.getUpdatedAt());
    }

    private static String normalizeStrategy(String strategy) {
        String normalized = StringUtils.hasText(strategy) ? strategy.trim().toUpperCase() : "PRIORITY";
        if (!STRATEGIES.contains(normalized)) {
            throw new ValidationException("INVALID_ROUTING_STRATEGY", "Unsupported routing strategy: " + normalized);
        }
        return normalized;
    }

    private static int normalizeWeight(Integer weight) {
        if (weight == null) {
            return 1;
        }
        if (weight < 0) {
            throw new ValidationException("INVALID_CHANNEL_WEIGHT", "weight must not be negative.");
        }
        return Math.max(1, weight);
    }

    private static String requireText(String value, String code, String message) {
        if (!StringUtils.hasText(value)) {
            throw new ValidationException(code, message);
        }
        return value.trim();
    }

    private static String normalizeText(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    public record ChannelView(long id, String name, long providerId, long modelId, String protocol,
                              int priority, int weight, boolean enabled, String strategy,
                              String baseUrlOverride, long selectionCount, Instant createdAt,
                              Instant updatedAt) {
    }

    public record RoutingSettingsView(String defaultStrategy) {
    }

    public record RouteResolutionView(long modelId, String modelCode, Long channelId, long providerId,
                                      String providerCode, String providerDisplayName, String protocol,
                                      String baseUrl, String apiKeyEnv, String strategy, int priority,
                                      int weight) {
    }

    public record RouteChoice(ModelProviderEntity provider, long channelId, String protocol, String baseUrl,
                              String strategy, int priority, int weight) {
    }

    public record SaveChannelCommand(String name, Long providerId, Long modelId, String protocol,
                                     Integer priority, Integer weight, Boolean enabled, String strategy,
                                     String baseUrlOverride) {
    }
}
