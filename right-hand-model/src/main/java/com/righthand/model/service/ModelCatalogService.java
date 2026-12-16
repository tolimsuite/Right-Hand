package com.righthand.model.service;

import com.righthand.communal.page.PageResult;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import com.righthand.model.infrastructure.persistence.ModelProtocolBindingEntity;
import com.righthand.model.infrastructure.persistence.ModelProtocolBindingRepository;
import com.righthand.support.error.NotFoundException;
import com.righthand.model.service.ModelChannelService.RouteChoice;
import com.righthand.support.error.ValidationException;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class ModelCatalogService {
    private static final int MAX_PAGE_SIZE = 100;

    private final AiModelRepository modelRepository;
    private final ModelProviderRepository providerRepository;
    private final ModelChannelService modelChannelService;
    private final ModelProtocolBindingRepository protocolBindingRepository;

    public ModelCatalogService(
            AiModelRepository modelRepository,
            ModelProviderRepository providerRepository,
            ModelChannelService modelChannelService,
            ModelProtocolBindingRepository protocolBindingRepository) {
        this.modelRepository = modelRepository;
        this.providerRepository = providerRepository;
        this.modelChannelService = modelChannelService;
        this.protocolBindingRepository = protocolBindingRepository;
    }

    @Transactional(readOnly = true)
    public ImageModelSpec requireImageModel(String modelCode) {
        if (!StringUtils.hasText(modelCode)) {
            throw new ValidationException("INVALID_MODEL_CODE", "modelCode is required.");
        }
        AiModelEntity model = modelRepository.findByModelCode(modelCode.trim())
                .filter(AiModelEntity::isEnabled)
                .filter(candidate -> "ACTIVE".equals(candidate.getLifecycleStatus()))
                .filter(candidate -> "IMAGE".equals(candidate.getCapability()))
                .orElseThrow(() -> new NotFoundException("MODEL_NOT_FOUND", "Image model was not found."));
        RouteChoice route = modelChannelService.resolveForModel(model);
        ModelProviderEntity provider = route != null
                ? route.provider()
                : providerRepository.findById(model.getProviderId())
                        .filter(ModelProviderEntity::isEnabled)
                        .orElseThrow(() -> new NotFoundException("MODEL_PROVIDER_NOT_FOUND", "Model provider is unavailable."));
        String protocol = route != null ? route.protocol() : provider.getProtocol();
        String baseUrl = route != null ? route.baseUrl() : provider.getBaseUrl();
        return new ImageModelSpec(
                model.getId(),
                model.getModelCode(),
                model.getDisplayName(),
                provider.getId(),
                provider.getCode(),
                protocol,
                baseUrl,
                provider.getApiKeyEnv(),
                model.getUnitCost(),
                protocolDefinition(model.getId(), "IMAGE", protocol));
    }

    @Transactional(readOnly = true)
    public List<ImageModelSpec> listImageModels() {
        return modelRepository.findByCapabilityAndEnabledTrueOrderByIdAsc("IMAGE").stream()
                .map(model -> requireImageModel(model.getModelCode()))
                .toList();
    }

    @Transactional(readOnly = true)
    public TextModelSpec requireTextModel(String modelCode) {
        if (!StringUtils.hasText(modelCode)) {
            throw new ValidationException("INVALID_MODEL_CODE", "modelCode is required.");
        }
        AiModelEntity model = modelRepository.findByModelCode(modelCode.trim())
                .filter(AiModelEntity::isEnabled)
                .filter(candidate -> "ACTIVE".equals(candidate.getLifecycleStatus()))
                .filter(candidate -> "TEXT".equals(candidate.getCapability()))
                .orElseThrow(() -> new NotFoundException("MODEL_NOT_FOUND", "Text model was not found."));
        RouteChoice route = modelChannelService.resolveForModel(model);
        ModelProviderEntity provider = route != null
                ? route.provider()
                : providerRepository.findById(model.getProviderId())
                        .filter(ModelProviderEntity::isEnabled)
                        .orElseThrow(() -> new NotFoundException("MODEL_PROVIDER_NOT_FOUND", "Model provider is unavailable."));
        String protocol = route != null ? route.protocol() : provider.getProtocol();
        String baseUrl = route != null ? route.baseUrl() : provider.getBaseUrl();
        return new TextModelSpec(
                model.getId(),
                model.getModelCode(),
                model.getDisplayName(),
                provider.getId(),
                provider.getCode(),
                protocol,
                baseUrl,
                provider.getApiKeyEnv(),
                model.getUnitCost());
    }

    @Transactional(readOnly = true)
    public MediaModelSpec requireMediaModel(String capability, String modelCode) {
        if (!StringUtils.hasText(capability)) {
            throw new ValidationException("INVALID_MODEL_CAPABILITY", "capability is required.");
        }
        if (!StringUtils.hasText(modelCode)) {
            throw new ValidationException("INVALID_MODEL_CODE", "modelCode is required.");
        }
        String normalizedCapability = capability.trim();
        AiModelEntity model = modelRepository.findByModelCode(modelCode.trim())
                .filter(AiModelEntity::isEnabled)
                .filter(candidate -> "ACTIVE".equals(candidate.getLifecycleStatus()))
                .filter(candidate -> normalizedCapability.equals(candidate.getCapability()))
                .orElseThrow(() -> new NotFoundException("MODEL_NOT_FOUND", "Media model was not found."));
        RouteChoice route = modelChannelService.resolveForModel(model);
        ModelProviderEntity provider = route != null
                ? route.provider()
                : providerRepository.findById(model.getProviderId())
                        .filter(ModelProviderEntity::isEnabled)
                        .orElseThrow(() -> new NotFoundException("MODEL_PROVIDER_NOT_FOUND", "Model provider is unavailable."));
        String protocol = route != null ? route.protocol() : provider.getProtocol();
        String baseUrl = route != null ? route.baseUrl() : provider.getBaseUrl();
        return new MediaModelSpec(
                model.getModelCode(),
                model.getCapability(),
                protocol,
                model.getUnitCost(),
                provider.getCode(),
                baseUrl,
                provider.getApiKeyEnv(),
                protocolDefinition(model.getId(), normalizedCapability, protocol));
    }

    private String protocolDefinition(long modelId, String capabilityCode, String protocol) {
        for (ModelProtocolBindingEntity binding
                : protocolBindingRepository.findByModelIdOrderBySortOrderAscIdAsc(modelId)) {
            if (capabilityCode.equals(binding.getCapabilityCode())
                    && protocol.equals(binding.getProtocol())
                    && StringUtils.hasText(binding.getDefinitionJson())) {
                return binding.getDefinitionJson();
            }
        }
        return null;
    }

    @Transactional(readOnly = true)
    public PageResult<AvailableModelView> listAvailableModels(String capability, int page, int size) {
        validatePage(page, size);
        PageRequest pageRequest = PageRequest.of(page, size);
        Page<AvailableModelView> result = StringUtils.hasText(capability)
                ? modelRepository.findAvailableModelsByCapability(capability.trim(), pageRequest)
                : modelRepository.findAvailableModels(pageRequest);
        return new PageResult<>(result.getContent(), page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public List<AvailableModelView> listAllAvailableModels(String capability) {
        if (!StringUtils.hasText(capability)) {
            return List.of();
        }
        return modelRepository.findAllAvailableModelsByCapability(capability.trim());
    }

    @Transactional(readOnly = true)
    public boolean isAvailableModel(String capability, String modelCode) {
        if (!StringUtils.hasText(capability) || !StringUtils.hasText(modelCode)) {
            return false;
        }
        return modelRepository.findByModelCode(modelCode.trim())
                .filter(AiModelEntity::isEnabled)
                .filter(model -> "ACTIVE".equals(model.getLifecycleStatus()))
                .filter(model -> capability.trim().equals(model.getCapability()))
                .flatMap(model -> providerRepository.findById(model.getProviderId()))
                .filter(ModelProviderEntity::isEnabled)
                .isPresent();
    }

    @Transactional(readOnly = true)
    public PricedModelSpec requirePricedModel(String modelCode, String capability) {
        if (!StringUtils.hasText(modelCode)) {
            throw new ValidationException("INVALID_MODEL_CODE", "modelCode is required.");
        }
        String capabilityFilter = StringUtils.hasText(capability) ? capability.trim() : null;
        AiModelEntity model = modelRepository.findByModelCode(modelCode.trim())
                .filter(AiModelEntity::isEnabled)
                .filter(candidate -> capabilityFilter == null || capabilityFilter.equals(candidate.getCapability()))
                .orElseThrow(() -> new NotFoundException("MODEL_NOT_FOUND", "Model was not found."));
        providerRepository.findById(model.getProviderId())
                .filter(ModelProviderEntity::isEnabled)
                .orElseThrow(() -> new NotFoundException("MODEL_PROVIDER_NOT_FOUND", "Model provider is unavailable."));
        return new PricedModelSpec(
                model.getId(),
                model.getModelCode(),
                model.getDisplayName(),
                model.getCapability(),
                model.getUnitCost());
    }

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException("INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
    }
}
