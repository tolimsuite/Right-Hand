package com.righthand.model.service;

import com.righthand.communal.page.PageResult;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class ModelAdminService {
    private static final int MAX_PAGE_SIZE = 100;

    private final ModelProviderRepository providerRepository;
    private final AiModelRepository modelRepository;
    private final Clock clock;

    public ModelAdminService(
            ModelProviderRepository providerRepository,
            AiModelRepository modelRepository,
            Clock clock) {
        this.providerRepository = providerRepository;
        this.modelRepository = modelRepository;
        this.clock = clock;
    }

    @Transactional
    public ModelProviderView createProvider(SaveModelProviderCommand command) {
        String code = command.code().trim();
        if (providerRepository.existsByCode(code)) {
            throw new ConflictException(
                    "MODEL_PROVIDER_CODE_CONFLICT", "A model provider with this code already exists.");
        }
        Instant now = clock.instant();
        ModelProviderEntity provider = providerRepository.save(new ModelProviderEntity(
                code,
                command.displayName().trim(),
                command.protocol().trim(),
                command.baseUrl().trim(),
                normalizeApiKeyEnv(command.apiKeyEnv()),
                command.enabled(),
                now));
        return toProviderView(provider);
    }

    @Transactional
    public ModelProviderView updateProvider(long providerId, SaveModelProviderCommand command) {
        ModelProviderEntity provider = requireProvider(providerId);
        String code = command.code().trim();
        if (providerRepository.existsByCodeAndIdNot(code, providerId)) {
            throw new ConflictException(
                    "MODEL_PROVIDER_CODE_CONFLICT", "A model provider with this code already exists.");
        }
        provider.update(
                code,
                command.displayName().trim(),
                command.protocol().trim(),
                command.baseUrl().trim(),
                normalizeApiKeyEnv(command.apiKeyEnv()),
                command.enabled(),
                clock.instant());
        providerRepository.save(provider);
        return toProviderView(provider);
    }

    @Transactional(readOnly = true)
    public ModelProviderView getProvider(long providerId) {
        return toProviderView(requireProvider(providerId));
    }

    @Transactional(readOnly = true)
    public PageResult<ModelProviderView> listProviders(int page, int size) {
        validatePage(page, size);
        Page<ModelProviderEntity> result = providerRepository.findAllByOrderByIdDesc(PageRequest.of(page, size));
        return new PageResult<>(
                result.stream().map(ModelAdminService::toProviderView).toList(),
                page,
                size,
                result.getTotalElements());
    }

    @Transactional
    public AiModelView createModel(SaveModelCommand command) {
        requireProviderExists(command.providerId());
        String modelCode = command.modelCode().trim();
        if (modelRepository.existsByModelCode(modelCode)) {
            throw new ConflictException("MODEL_CODE_CONFLICT", "A model with this code already exists.");
        }
        Instant now = clock.instant();
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                command.providerId(),
                modelCode,
                command.displayName().trim(),
                command.capability().trim(),
                normalizeUnitCost(command.unitCost()),
                command.enabled(),
                now));
        return toModelView(model);
    }

    @Transactional
    public AiModelView updateModel(long modelId, SaveModelCommand command) {
        AiModelEntity model = requireModel(modelId);
        requireProviderExists(command.providerId());
        String modelCode = command.modelCode().trim();
        if (modelRepository.existsByModelCodeAndIdNot(modelCode, modelId)) {
            throw new ConflictException("MODEL_CODE_CONFLICT", "A model with this code already exists.");
        }
        model.update(
                command.providerId(),
                modelCode,
                command.displayName().trim(),
                command.capability().trim(),
                normalizeUnitCost(command.unitCost()),
                command.enabled(),
                clock.instant());
        modelRepository.save(model);
        return toModelView(model);
    }

    @Transactional(readOnly = true)
    public AiModelView getModel(long modelId) {
        return toModelView(requireModel(modelId));
    }

    @Transactional(readOnly = true)
    public PageResult<AiModelView> listModels(String capability, int page, int size) {
        validatePage(page, size);
        PageRequest pageRequest = PageRequest.of(page, size);
        Page<AiModelEntity> result = StringUtils.hasText(capability)
                ? modelRepository.findByCapabilityOrderByIdDesc(capability.trim(), pageRequest)
                : modelRepository.findAllByOrderByIdDesc(pageRequest);
        return new PageResult<>(
                result.stream().map(ModelAdminService::toModelView).toList(),
                page,
                size,
                result.getTotalElements());
    }

    private ModelProviderEntity requireProvider(long providerId) {
        return providerRepository.findById(providerId)
                .orElseThrow(() -> new NotFoundException("MODEL_PROVIDER_NOT_FOUND", "Model provider was not found."));
    }

    private void requireProviderExists(long providerId) {
        if (!providerRepository.existsById(providerId)) {
            throw new NotFoundException("MODEL_PROVIDER_NOT_FOUND", "Model provider was not found.");
        }
    }

    private AiModelEntity requireModel(long modelId) {
        return modelRepository.findById(modelId)
                .orElseThrow(() -> new NotFoundException("MODEL_NOT_FOUND", "Model was not found."));
    }

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException("INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
    }

    private static String normalizeApiKeyEnv(String apiKeyEnv) {
        return StringUtils.hasText(apiKeyEnv) ? apiKeyEnv.trim() : null;
    }

    private static BigDecimal normalizeUnitCost(BigDecimal unitCost) {
        return unitCost.setScale(4, RoundingMode.UNNECESSARY);
    }

    private static ModelProviderView toProviderView(ModelProviderEntity provider) {
        return new ModelProviderView(
                provider.getId(),
                provider.getCode(),
                provider.getDisplayName(),
                provider.getProtocol(),
                provider.getBaseUrl(),
                provider.getApiKeyEnv(),
                provider.isEnabled(),
                provider.getCreatedAt(),
                provider.getUpdatedAt());
    }

    private static AiModelView toModelView(AiModelEntity model) {
        return new AiModelView(
                model.getId(),
                model.getProviderId(),
                model.getModelCode(),
                model.getDisplayName(),
                model.getCapability(),
                model.getUnitCost(),
                model.isEnabled(),
                model.getCreatedAt(),
                model.getUpdatedAt());
    }
}
