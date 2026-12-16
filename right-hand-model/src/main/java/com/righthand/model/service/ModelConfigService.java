package com.righthand.model.service;

import com.righthand.communal.page.PageResult;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelBusinessBindingEntity;
import com.righthand.model.infrastructure.persistence.ModelBusinessBindingRepository;
import com.righthand.model.infrastructure.persistence.ModelFuncConfigEntity;
import com.righthand.model.infrastructure.persistence.ModelFuncConfigRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import com.righthand.model.infrastructure.persistence.ModelUserAiConfigEntity;
import com.righthand.model.infrastructure.persistence.ModelUserAiConfigRepository;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class ModelConfigService {
    private final ModelFuncConfigRepository funcConfigRepository;
    private final ModelBusinessBindingRepository businessBindingRepository;
    private final ModelUserAiConfigRepository userAiConfigRepository;
    private final AiModelRepository modelRepository;
    private final ModelProviderRepository providerRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public ModelConfigService(
            ModelFuncConfigRepository funcConfigRepository,
            ModelBusinessBindingRepository businessBindingRepository,
            ModelUserAiConfigRepository userAiConfigRepository,
            AiModelRepository modelRepository,
            ModelProviderRepository providerRepository,
            ObjectMapper objectMapper,
            Clock clock) {
        this.funcConfigRepository = funcConfigRepository;
        this.businessBindingRepository = businessBindingRepository;
        this.userAiConfigRepository = userAiConfigRepository;
        this.modelRepository = modelRepository;
        this.providerRepository = providerRepository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResult<FuncConfigView> listFuncConfigs(String keyword, String modelType, int page, int size) {
        PageRequest pageRequest = ModelPaging.of(page, size);
        Specification<ModelFuncConfigEntity> spec = (root, query, cb) -> cb.conjunction();
        if (StringUtils.hasText(keyword)) {
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("funcName")), pattern),
                    cb.like(cb.lower(root.get("funcCode")), pattern)));
        }
        if (StringUtils.hasText(modelType)) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("modelType"), modelType.trim()));
        }
        Page<ModelFuncConfigEntity> result = funcConfigRepository.findAll(spec, pageRequest);
        return new PageResult<>(result.stream().map(this::toFuncConfigView).toList(), page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public FuncConfigView getFuncConfig(long funcConfigId) {
        return toFuncConfigView(requireFuncConfig(funcConfigId));
    }

    @Transactional
    public FuncConfigView createFuncConfig(SaveFuncConfigCommand command) {
        String funcCode = requireText(command.funcCode(), "INVALID_FUNC_CODE", "funcCode is required.");
        if (funcConfigRepository.existsByFuncCode(funcCode)) {
            throw new ConflictException("FUNC_CONFIG_CODE_CONFLICT", "A function config with this code already exists.");
        }
        Instant now = clock.instant();
        ModelFuncConfigEntity entity = new ModelFuncConfigEntity();
        entity.setFuncCode(funcCode);
        applyFuncConfig(entity, command);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        return toFuncConfigView(funcConfigRepository.save(entity));
    }

    @Transactional
    public FuncConfigView updateFuncConfig(long funcConfigId, SaveFuncConfigCommand command) {
        ModelFuncConfigEntity entity = requireFuncConfig(funcConfigId);
        String funcCode = requireText(command.funcCode(), "INVALID_FUNC_CODE", "funcCode is required.");
        if (funcConfigRepository.existsByFuncCodeAndIdNot(funcCode, funcConfigId)) {
            throw new ConflictException("FUNC_CONFIG_CODE_CONFLICT", "A function config with this code already exists.");
        }
        String previousCode = entity.getFuncCode();
        entity.setFuncCode(funcCode);
        applyFuncConfig(entity, command);
        entity.setUpdatedAt(clock.instant());
        if (!previousCode.equals(funcCode)) {
            List<ModelBusinessBindingEntity> bindings = businessBindingRepository.findByFuncCodeOrderBySortOrderAscIdAsc(previousCode);
            for (ModelBusinessBindingEntity binding : bindings) {
                binding.setFuncCode(funcCode);
                binding.setUpdatedAt(clock.instant());
                businessBindingRepository.save(binding);
            }
        }
        return toFuncConfigView(funcConfigRepository.save(entity));
    }

    @Transactional
    public void deleteFuncConfig(long funcConfigId) {
        ModelFuncConfigEntity entity = requireFuncConfig(funcConfigId);
        businessBindingRepository.deleteByFuncCode(entity.getFuncCode());
        funcConfigRepository.delete(entity);
    }

    @Transactional(readOnly = true)
    public PageResult<FuncModelView> listModelsByFunc(String funcCode, int page, int size) {
        ModelPaging.of(page, size);
        if (!StringUtils.hasText(funcCode)) {
            throw new ValidationException("INVALID_FUNC_CODE", "funcCode is required.");
        }
        ModelFuncConfigEntity config = funcConfigRepository.findByFuncCode(funcCode.trim())
                .orElseThrow(() -> new NotFoundException("FUNC_CONFIG_NOT_FOUND", "Function config was not found."));
        List<Long> modelIds = parseModelIds(config.getModelIdsJson());
        Map<Long, AiModelEntity> models = modelRepository.findAllById(modelIds).stream()
                .collect(Collectors.toMap(AiModelEntity::getId, Function.identity()));
        List<FuncModelView> available = new ArrayList<>();
        for (Long modelId : modelIds) {
            AiModelEntity model = models.get(modelId);
            if (model == null || !model.isEnabled() || model.isRetired()) continue;
            available.add(new FuncModelView(model.getId(), model.getModelCode(), model.getDisplayName(),
                    model.getCapability(), model.getUnitCost(), model.isEnabled(), model.getLifecycleStatus()));
        }
        int from = Math.min(page * size, available.size());
        int to = Math.min(from + size, available.size());
        return new PageResult<>(available.subList(from, to), page, size, available.size());
    }

    @Transactional(readOnly = true)
    public PageResult<BusinessBindingView> listBusinessBindings(
            String funcCode, Long modelId, int page, int size) {
        PageRequest pageRequest = ModelPaging.of(page, size);
        Specification<ModelBusinessBindingEntity> spec = (root, query, cb) -> cb.conjunction();
        if (StringUtils.hasText(funcCode)) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("funcCode"), funcCode.trim()));
        }
        if (modelId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("modelId"), modelId));
        }
        Page<ModelBusinessBindingEntity> result = businessBindingRepository.findAll(spec, pageRequest);
        return new PageResult<>(result.stream().map(ModelConfigService::toBindingView).toList(),
                page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public BusinessBindingView getBusinessBinding(long bindingId) {
        return toBindingView(requireBinding(bindingId));
    }

    @Transactional
    public BusinessBindingView createBusinessBinding(SaveBusinessBindingCommand command) {
        String funcCode = requireText(command.funcCode(), "INVALID_FUNC_CODE", "funcCode is required.");
        if (command.modelId() == null) {
            throw new ValidationException("INVALID_MODEL_ID", "modelId is required.");
        }
        requireModel(command.modelId());
        String capabilityCode = command.capabilityCode() == null ? "" : command.capabilityCode().trim();
        if (businessBindingRepository.existsByFuncCodeAndModelIdAndCapabilityCode(funcCode, command.modelId(), capabilityCode)) {
            throw new ConflictException("BUSINESS_BINDING_CONFLICT", "This business model binding already exists.");
        }
        Instant now = clock.instant();
        ModelBusinessBindingEntity entity = new ModelBusinessBindingEntity();
        entity.setFuncCode(funcCode);
        entity.setModelId(command.modelId());
        entity.setCapabilityCode(capabilityCode);
        applyBinding(entity, command);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        return toBindingView(businessBindingRepository.save(entity));
    }

    @Transactional
    public BusinessBindingView updateBusinessBinding(long bindingId, SaveBusinessBindingCommand command) {
        ModelBusinessBindingEntity entity = requireBinding(bindingId);
        String funcCode = requireText(command.funcCode(), "INVALID_FUNC_CODE", "funcCode is required.");
        if (command.modelId() == null) {
            throw new ValidationException("INVALID_MODEL_ID", "modelId is required.");
        }
        requireModel(command.modelId());
        String capabilityCode = command.capabilityCode() == null ? "" : command.capabilityCode().trim();
        boolean conflict = businessBindingRepository.existsByFuncCodeAndModelIdAndCapabilityCode(
                funcCode, command.modelId(), capabilityCode)
                && !(entity.getFuncCode().equals(funcCode) && entity.getModelId().equals(command.modelId())
                        && entity.getCapabilityCode().equals(capabilityCode));
        if (conflict) {
            throw new ConflictException("BUSINESS_BINDING_CONFLICT", "This business model binding already exists.");
        }
        entity.setFuncCode(funcCode);
        entity.setModelId(command.modelId());
        entity.setCapabilityCode(capabilityCode);
        applyBinding(entity, command);
        entity.setUpdatedAt(clock.instant());
        return toBindingView(businessBindingRepository.save(entity));
    }

    @Transactional
    public void deleteBusinessBinding(long bindingId) {
        businessBindingRepository.delete(requireBinding(bindingId));
    }

    @Transactional(readOnly = true)
    public PageResult<UserAiConfigView> listUserAiConfigs(Long userId, Long providerId, int page, int size) {
        PageRequest pageRequest = ModelPaging.of(page, size);
        Specification<ModelUserAiConfigEntity> spec = (root, query, cb) -> cb.conjunction();
        if (userId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("userId"), userId));
        }
        if (providerId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("providerId"), providerId));
        }
        Page<ModelUserAiConfigEntity> result = userAiConfigRepository.findAll(spec, pageRequest);
        return new PageResult<>(result.stream().map(ModelConfigService::toUserConfigView).toList(),
                page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public UserAiConfigView getUserAiConfig(long configId) {
        return toUserConfigView(requireUserConfig(configId));
    }

    @Transactional
    public UserAiConfigView createUserAiConfig(SaveUserAiConfigCommand command) {
        if (command.userId() == null || command.userId() <= 0) {
            throw new ValidationException("INVALID_USER_ID", "userId must be positive.");
        }
        if (command.providerId() == null) {
            throw new ValidationException("INVALID_PROVIDER_ID", "providerId is required.");
        }
        if (providerRepository.findById(command.providerId()).isEmpty()) {
            throw new NotFoundException("MODEL_PROVIDER_NOT_FOUND", "Model provider was not found.");
        }
        if (userAiConfigRepository.existsByUserIdAndProviderId(command.userId(), command.providerId())) {
            throw new ConflictException("USER_AI_CONFIG_CONFLICT", "A user AI config already exists for this provider.");
        }
        Instant now = clock.instant();
        ModelUserAiConfigEntity entity = new ModelUserAiConfigEntity();
        entity.setUserId(command.userId());
        entity.setProviderId(command.providerId());
        entity.setCustomBaseUrl(normalize(command.customBaseUrl()));
        entity.setCustomApiKey(normalize(command.customApiKey()));
        entity.setCustomApiKeyHint(hintOf(command.customApiKey()));
        entity.setEnabled(command.enabled() == null || command.enabled());
        entity.setRemark(normalize(command.remark()));
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        return toUserConfigView(userAiConfigRepository.save(entity));
    }

    @Transactional
    public UserAiConfigView updateUserAiConfig(long configId, SaveUserAiConfigCommand command) {
        ModelUserAiConfigEntity entity = requireUserConfig(configId);
        if (StringUtils.hasText(command.customBaseUrl())) {
            entity.setCustomBaseUrl(command.customBaseUrl().trim());
        }
        if (StringUtils.hasText(command.customApiKey())) {
            entity.setCustomApiKey(command.customApiKey().trim());
            entity.setCustomApiKeyHint(hintOf(command.customApiKey()));
        }
        if (command.enabled() != null) {
            entity.setEnabled(command.enabled());
        }
        if (command.remark() != null) {
            entity.setRemark(normalize(command.remark()));
        }
        entity.setUpdatedAt(clock.instant());
        return toUserConfigView(userAiConfigRepository.save(entity));
    }

    @Transactional
    public void deleteUserAiConfig(long configId) {
        userAiConfigRepository.delete(requireUserConfig(configId));
    }

    private void applyFuncConfig(ModelFuncConfigEntity entity, SaveFuncConfigCommand command) {
        entity.setFuncName(requireText(command.funcName(), "INVALID_FUNC_NAME", "funcName is required."));
        entity.setModelType(normalize(command.modelType()));
        entity.setGenerateMode(normalize(command.generateMode()));
        List<Long> modelIds = command.modelIds() == null ? List.of() : new ArrayList<>(new LinkedHashSet<>(command.modelIds()));
        validateModelIds(modelIds);
        entity.setModelIdsJson(writeJson(modelIds));
        entity.setStatus(StringUtils.hasText(command.status()) ? command.status().trim().toUpperCase() : "ENABLED");
        entity.setRemark(normalize(command.remark()));
    }

    private void applyBinding(ModelBusinessBindingEntity entity, SaveBusinessBindingCommand command) {
        entity.setDefaultCapability(Boolean.TRUE.equals(command.defaultCapability()));
        String defaultsJson = normalize(command.defaultsJson());
        if (defaultsJson != null) {
            validateJson(defaultsJson, "INVALID_BINDING_DEFAULTS", "defaultsJson must be valid JSON.");
        }
        entity.setDefaultsJson(defaultsJson);
        entity.setSortOrder(command.sortOrder() == null ? 0 : command.sortOrder());
    }

    private void validateModelIds(List<Long> modelIds) {
        if (modelIds.isEmpty()) return;
        long found = modelRepository.findAllById(modelIds).size();
        if (found != modelIds.size()) {
            throw new NotFoundException("MODEL_NOT_FOUND", "One or more models were not found.");
        }
    }

    private FuncConfigView toFuncConfigView(ModelFuncConfigEntity entity) {
        return new FuncConfigView(entity.getId(), entity.getFuncName(), entity.getFuncCode(), entity.getModelType(),
                entity.getGenerateMode(), parseModelIds(entity.getModelIdsJson()), entity.getStatus(),
                entity.getRemark(), entity.getCreatedAt(), entity.getUpdatedAt());
    }

    private List<Long> parseModelIds(String json) {
        if (!StringUtils.hasText(json)) return List.of();
        try {
            JsonNode node = objectMapper.readTree(json);
            List<Long> ids = new ArrayList<>();
            if (node.isArray()) {
                for (JsonNode item : node) ids.add(item.longValue());
            }
            return ids;
        } catch (JacksonException exception) {
            return List.of();
        }
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new ValidationException("INVALID_FUNC_CONFIG", "modelIds cannot be serialized.");
        }
    }

    private void validateJson(String json, String code, String message) {
        try {
            objectMapper.readTree(json);
        } catch (JacksonException exception) {
            throw new ValidationException(code, message);
        }
    }

    private ModelFuncConfigEntity requireFuncConfig(long id) {
        return funcConfigRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("FUNC_CONFIG_NOT_FOUND", "Function config was not found."));
    }

    private ModelBusinessBindingEntity requireBinding(long id) {
        return businessBindingRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("BUSINESS_BINDING_NOT_FOUND", "Business model binding was not found."));
    }

    private ModelUserAiConfigEntity requireUserConfig(long id) {
        return userAiConfigRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("USER_AI_CONFIG_NOT_FOUND", "User AI config was not found."));
    }

    private AiModelEntity requireModel(long modelId) {
        return modelRepository.findById(modelId)
                .orElseThrow(() -> new NotFoundException("MODEL_NOT_FOUND", "Model was not found."));
    }

    private static String requireText(String value, String code, String message) {
        if (!StringUtils.hasText(value)) {
            throw new ValidationException(code, message);
        }
        return value.trim();
    }

    private static String normalize(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private static String hintOf(String value) {
        if (!StringUtils.hasText(value)) return null;
        String trimmed = value.trim();
        String tail = trimmed.length() <= 4 ? trimmed : trimmed.substring(trimmed.length() - 4);
        return "****" + tail;
    }

    private static BusinessBindingView toBindingView(ModelBusinessBindingEntity entity) {
        return new BusinessBindingView(entity.getId(), entity.getFuncCode(), entity.getModelId(),
                entity.getCapabilityCode(), entity.isDefaultCapability(), entity.getDefaultsJson(),
                entity.getSortOrder(), entity.getCreatedAt(), entity.getUpdatedAt());
    }

    private static UserAiConfigView toUserConfigView(ModelUserAiConfigEntity entity) {
        return new UserAiConfigView(entity.getId(), entity.getUserId(), entity.getProviderId(),
                entity.getCustomBaseUrl(), entity.getCustomApiKeyHint(), entity.isEnabled(), entity.getRemark(),
                entity.getCreatedAt(), entity.getUpdatedAt());
    }

    public record FuncConfigView(long id, String funcName, String funcCode, String modelType,
                                 String generateMode, List<Long> modelIds, String status, String remark,
                                 Instant createdAt, Instant updatedAt) {
    }

    public record FuncModelView(long modelId, String modelCode, String displayName, String capability,
                                BigDecimal unitCost, boolean enabled, String lifecycleStatus) {
    }

    public record BusinessBindingView(long id, String funcCode, long modelId, String capabilityCode,
                                      boolean defaultCapability, String defaultsJson, int sortOrder,
                                      Instant createdAt, Instant updatedAt) {
    }

    public record UserAiConfigView(long id, long userId, long providerId, String customBaseUrl,
                                   String customApiKeyHint, boolean enabled, String remark,
                                   Instant createdAt, Instant updatedAt) {
    }

    public record SaveFuncConfigCommand(String funcName, String funcCode, String modelType,
                                        String generateMode, List<Long> modelIds, String status, String remark) {
    }

    public record SaveBusinessBindingCommand(String funcCode, Long modelId, String capabilityCode,
                                              Boolean defaultCapability, String defaultsJson, Integer sortOrder) {
    }

    public record SaveUserAiConfigCommand(Long userId, Long providerId, String customBaseUrl,
                                          String customApiKey, Boolean enabled, String remark) {
    }
}
