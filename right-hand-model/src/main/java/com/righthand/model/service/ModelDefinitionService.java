package com.righthand.model.service;

import com.righthand.communal.page.PageResult;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelAliasEntity;
import com.righthand.model.infrastructure.persistence.ModelAliasRepository;
import com.righthand.model.infrastructure.persistence.ModelCapabilityEntity;
import com.righthand.model.infrastructure.persistence.ModelCapabilityRepository;
import com.righthand.model.infrastructure.persistence.ModelChannelEntity;
import com.righthand.model.infrastructure.persistence.ModelChannelRepository;
import com.righthand.model.infrastructure.persistence.ModelConnectionEntity;
import com.righthand.model.infrastructure.persistence.ModelConnectionRepository;
import com.righthand.model.infrastructure.persistence.ModelParameterTemplateEntity;
import com.righthand.model.infrastructure.persistence.ModelParameterTemplateRepository;
import com.righthand.model.infrastructure.persistence.ModelProtocolBindingEntity;
import com.righthand.model.infrastructure.persistence.ModelProtocolBindingRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class ModelDefinitionService {
    private final AiModelRepository modelRepository;
    private final ModelProviderRepository providerRepository;
    private final ModelCapabilityRepository capabilityRepository;
    private final ModelProtocolBindingRepository bindingRepository;
    private final ModelAliasRepository aliasRepository;
    private final ModelConnectionRepository connectionRepository;
    private final ModelParameterTemplateRepository templateRepository;
    private final ModelChannelRepository channelRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public ModelDefinitionService(
            AiModelRepository modelRepository,
            ModelProviderRepository providerRepository,
            ModelCapabilityRepository capabilityRepository,
            ModelProtocolBindingRepository bindingRepository,
            ModelAliasRepository aliasRepository,
            ModelConnectionRepository connectionRepository,
            ModelParameterTemplateRepository templateRepository,
            ModelChannelRepository channelRepository,
            ObjectMapper objectMapper,
            Clock clock) {
        this.modelRepository = modelRepository;
        this.providerRepository = providerRepository;
        this.capabilityRepository = capabilityRepository;
        this.bindingRepository = bindingRepository;
        this.aliasRepository = aliasRepository;
        this.connectionRepository = connectionRepository;
        this.templateRepository = templateRepository;
        this.channelRepository = channelRepository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<CapabilityView> listCapabilities(long modelId) {
        requireModel(modelId);
        return capabilityRepository.findByModelIdOrderBySortOrderAscIdAsc(modelId).stream()
                .map(ModelDefinitionService::toCapabilityView)
                .toList();
    }

    @Transactional
    public CapabilityView createCapability(long modelId, SaveCapabilityCommand command) {
        requireModel(modelId);
        String capabilityCode = requireText(command.capabilityCode(), "INVALID_CAPABILITY_CODE", "capabilityCode is required.");
        if (capabilityRepository.existsByModelIdAndCapabilityCode(modelId, capabilityCode)) {
            throw new ConflictException("MODEL_CAPABILITY_CONFLICT", "This model already has the capability.");
        }
        Instant now = clock.instant();
        ModelCapabilityEntity entity = new ModelCapabilityEntity();
        entity.setModelId(modelId);
        entity.setCapabilityCode(capabilityCode);
        entity.setGenerateMode(normalizeText(command.generateMode()));
        entity.setDefinitionJson(validateJson(command.definitionJson(), "INVALID_CAPABILITY_DEFINITION", "Capability definition must be valid JSON."));
        entity.setSortOrder(command.sortOrder() == null ? 0 : command.sortOrder());
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        return toCapabilityView(capabilityRepository.save(entity));
    }

    @Transactional
    public CapabilityView updateCapability(long modelId, long capabilityId, SaveCapabilityCommand command) {
        requireModel(modelId);
        ModelCapabilityEntity entity = capabilityRepository.findByIdAndModelId(capabilityId, modelId)
                .orElseThrow(() -> new NotFoundException("MODEL_CAPABILITY_NOT_FOUND", "Model capability was not found."));
        String capabilityCode = requireText(command.capabilityCode(), "INVALID_CAPABILITY_CODE", "capabilityCode is required.");
        if (!capabilityCode.equals(entity.getCapabilityCode())
                && capabilityRepository.existsByModelIdAndCapabilityCode(modelId, capabilityCode)) {
            throw new ConflictException("MODEL_CAPABILITY_CONFLICT", "This model already has the capability.");
        }
        entity.setCapabilityCode(capabilityCode);
        entity.setGenerateMode(normalizeText(command.generateMode()));
        entity.setDefinitionJson(validateJson(command.definitionJson(), "INVALID_CAPABILITY_DEFINITION", "Capability definition must be valid JSON."));
        entity.setSortOrder(command.sortOrder() == null ? 0 : command.sortOrder());
        entity.setUpdatedAt(clock.instant());
        return toCapabilityView(capabilityRepository.save(entity));
    }

    @Transactional
    public void deleteCapability(long modelId, long capabilityId) {
        requireModel(modelId);
        ModelCapabilityEntity entity = capabilityRepository.findByIdAndModelId(capabilityId, modelId)
                .orElseThrow(() -> new NotFoundException("MODEL_CAPABILITY_NOT_FOUND", "Model capability was not found."));
        List<ModelProtocolBindingEntity> bindings = bindingRepository.findByModelIdOrderBySortOrderAscIdAsc(modelId).stream()
                .filter(binding -> entity.getCapabilityCode().equals(binding.getCapabilityCode()))
                .toList();
        if (!bindings.isEmpty()) {
            throw new ConflictException("MODEL_CAPABILITY_IN_USE", "Model capability still has protocol bindings.");
        }
        capabilityRepository.delete(entity);
    }

    @Transactional(readOnly = true)
    public List<ProtocolBindingView> listProtocolBindings(long modelId) {
        requireModel(modelId);
        return bindingRepository.findByModelIdOrderBySortOrderAscIdAsc(modelId).stream()
                .map(ModelDefinitionService::toBindingView)
                .toList();
    }

    @Transactional
    public ProtocolBindingView createProtocolBinding(long modelId, SaveProtocolBindingCommand command) {
        requireModel(modelId);
        String capabilityCode = requireText(command.capabilityCode(), "INVALID_CAPABILITY_CODE", "capabilityCode is required.");
        String bindingCode = requireText(command.bindingCode(), "INVALID_BINDING_CODE", "bindingCode is required.");
        String protocol = requireText(command.protocol(), "INVALID_PROTOCOL", "protocol is required.");
        if (bindingRepository.existsByModelIdAndCapabilityCodeAndBindingCode(modelId, capabilityCode, bindingCode)) {
            throw new ConflictException("MODEL_PROTOCOL_BINDING_CONFLICT", "This protocol binding already exists.");
        }
        Instant now = clock.instant();
        ModelProtocolBindingEntity entity = new ModelProtocolBindingEntity();
        entity.setModelId(modelId);
        entity.setCapabilityCode(capabilityCode);
        entity.setBindingCode(bindingCode);
        entity.setProtocol(protocol);
        entity.setDefinitionJson(validateJson(command.definitionJson(), "INVALID_BINDING_DEFINITION", "Binding definition must be valid JSON."));
        entity.setSortOrder(command.sortOrder() == null ? 0 : command.sortOrder());
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        return toBindingView(bindingRepository.save(entity));
    }

    @Transactional
    public ProtocolBindingView updateProtocolBinding(long modelId, long bindingId, SaveProtocolBindingCommand command) {
        requireModel(modelId);
        ModelProtocolBindingEntity entity = bindingRepository.findByIdAndModelId(bindingId, modelId)
                .orElseThrow(() -> new NotFoundException("MODEL_PROTOCOL_BINDING_NOT_FOUND", "Protocol binding was not found."));
        String capabilityCode = requireText(command.capabilityCode(), "INVALID_CAPABILITY_CODE", "capabilityCode is required.");
        String bindingCode = requireText(command.bindingCode(), "INVALID_BINDING_CODE", "bindingCode is required.");
        if (!capabilityCode.equals(entity.getCapabilityCode()) || !bindingCode.equals(entity.getBindingCode())) {
            if (bindingRepository.existsByModelIdAndCapabilityCodeAndBindingCode(modelId, capabilityCode, bindingCode)) {
                throw new ConflictException("MODEL_PROTOCOL_BINDING_CONFLICT", "This protocol binding already exists.");
            }
        }
        entity.setCapabilityCode(capabilityCode);
        entity.setBindingCode(bindingCode);
        entity.setProtocol(requireText(command.protocol(), "INVALID_PROTOCOL", "protocol is required."));
        entity.setDefinitionJson(validateJson(command.definitionJson(), "INVALID_BINDING_DEFINITION", "Binding definition must be valid JSON."));
        entity.setSortOrder(command.sortOrder() == null ? 0 : command.sortOrder());
        entity.setUpdatedAt(clock.instant());
        return toBindingView(bindingRepository.save(entity));
    }

    @Transactional
    public void deleteProtocolBinding(long modelId, long bindingId) {
        requireModel(modelId);
        ModelProtocolBindingEntity entity = bindingRepository.findByIdAndModelId(bindingId, modelId)
                .orElseThrow(() -> new NotFoundException("MODEL_PROTOCOL_BINDING_NOT_FOUND", "Protocol binding was not found."));
        bindingRepository.delete(entity);
    }

    @Transactional(readOnly = true)
    public PageResult<ModelAliasView> listAliases(Long modelId, int page, int size) {
        PageRequest pageRequest = ModelPaging.of(page, size);
        Page<ModelAliasEntity> result = modelId == null
                ? aliasRepository.findAllByOrderByIdDesc(pageRequest)
                : aliasRepository.findByModelIdOrderByIdDesc(modelId, pageRequest);
        return new PageResult<>(result.stream().map(ModelDefinitionService::toAliasView).toList(), page, size, result.getTotalElements());
    }

    @Transactional
    public ModelAliasView createAlias(SaveAliasCommand command) {
        AiModelEntity target = requireModel(command.modelId() == null ? -1 : command.modelId());
        String legacyCode = requireText(command.legacyModelCode(), "INVALID_LEGACY_MODEL_CODE", "legacyModelCode is required.");
        if (aliasRepository.existsByLegacyModelCode(legacyCode)) {
            throw new ConflictException("MODEL_ALIAS_CONFLICT", "This legacy model code is already aliased.");
        }
        verifyAliasTarget(target.getId(), command.capabilityCode(), command.bindingCode());
        Instant now = clock.instant();
        ModelAliasEntity entity = new ModelAliasEntity();
        entity.setLegacyModelId(command.legacyModelId());
        entity.setLegacyModelCode(legacyCode);
        entity.setModelId(target.getId());
        entity.setCapabilityCode(normalizeText(command.capabilityCode()));
        entity.setBindingCode(normalizeText(command.bindingCode()));
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        return toAliasView(aliasRepository.save(entity));
    }

    @Transactional
    public ModelAliasView updateAlias(long aliasId, SaveAliasCommand command) {
        ModelAliasEntity entity = aliasRepository.findById(aliasId)
                .orElseThrow(() -> new NotFoundException("MODEL_ALIAS_NOT_FOUND", "Model alias was not found."));
        AiModelEntity target = requireModel(command.modelId() == null ? -1 : command.modelId());
        String legacyCode = requireText(command.legacyModelCode(), "INVALID_LEGACY_MODEL_CODE", "legacyModelCode is required.");
        if (aliasRepository.existsByLegacyModelCodeAndIdNot(legacyCode, aliasId)) {
            throw new ConflictException("MODEL_ALIAS_CONFLICT", "This legacy model code is already aliased.");
        }
        verifyAliasTarget(target.getId(), command.capabilityCode(), command.bindingCode());
        entity.setLegacyModelId(command.legacyModelId());
        entity.setLegacyModelCode(legacyCode);
        entity.setModelId(target.getId());
        entity.setCapabilityCode(normalizeText(command.capabilityCode()));
        entity.setBindingCode(normalizeText(command.bindingCode()));
        entity.setUpdatedAt(clock.instant());
        return toAliasView(aliasRepository.save(entity));
    }

    @Transactional
    public void deleteAlias(long aliasId) {
        ModelAliasEntity entity = aliasRepository.findById(aliasId)
                .orElseThrow(() -> new NotFoundException("MODEL_ALIAS_NOT_FOUND", "Model alias was not found."));
        aliasRepository.delete(entity);
    }

    @Transactional(readOnly = true)
    public List<ModelConnectionView> listConnections(long modelId) {
        requireModel(modelId);
        return connectionRepository.findByModelIdOrderByRevisionDesc(modelId).stream()
                .map(ModelDefinitionService::toConnectionView)
                .toList();
    }

    @Transactional(readOnly = true)
    public ModelConnectionView currentConnection(long modelId) {
        requireModel(modelId);
        return connectionRepository.findFirstByModelIdOrderByRevisionDesc(modelId)
                .map(ModelDefinitionService::toConnectionView)
                .orElseThrow(() -> new NotFoundException("MODEL_CONNECTION_NOT_FOUND", "Model connection was not found."));
    }

    @Transactional
    public ModelConnectionView createConnection(long modelId, SaveConnectionCommand command) {
        requireModel(modelId);
        String baseUrl = requireText(command.baseUrl(), "INVALID_BASE_URL", "baseUrl is required.");
        int revision = connectionRepository.findFirstByModelIdOrderByRevisionDesc(modelId)
                .map(existing -> existing.getRevision() + 1)
                .orElse(1);
        Instant now = clock.instant();
        ModelConnectionEntity entity = new ModelConnectionEntity();
        entity.setModelId(modelId);
        entity.setRevision(revision);
        entity.setBaseUrl(baseUrl);
        entity.setCredentialHint(normalizeText(command.credentialHint()));
        entity.setCredentialRef(normalizeText(command.credentialRef()));
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        return toConnectionView(connectionRepository.save(entity));
    }

    @Transactional(readOnly = true)
    public PageResult<ParameterTemplateView> listParameterTemplates(int page, int size) {
        PageRequest pageRequest = ModelPaging.of(page, size);
        Page<ModelParameterTemplateEntity> result = templateRepository.findAllByOrderByIdDesc(pageRequest);
        return new PageResult<>(result.stream().map(ModelDefinitionService::toTemplateView).toList(), page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public ParameterTemplateView getParameterTemplate(long templateId) {
        return toTemplateView(requireTemplate(templateId));
    }

    @Transactional
    public ParameterTemplateView createParameterTemplate(SaveParameterTemplateCommand command) {
        String templateCode = requireText(command.templateCode(), "INVALID_TEMPLATE_CODE", "templateCode is required.");
        if (templateRepository.findByTemplateCode(templateCode).isPresent()) {
            throw new ConflictException("PARAMETER_TEMPLATE_CODE_CONFLICT", "A parameter template with this code already exists.");
        }
        Instant now = clock.instant();
        ModelParameterTemplateEntity entity = new ModelParameterTemplateEntity();
        entity.setTemplateCode(templateCode);
        entity.setName(requireText(command.name(), "INVALID_TEMPLATE_NAME", "name is required."));
        entity.setCapabilityCode(normalizeText(command.capabilityCode()));
        entity.setSchemaJson(requireJson(command.schemaJson(), "INVALID_PARAMETER_SCHEMA", "schemaJson must be valid JSON."));
        entity.setDefaultsJson(validateJson(command.defaultsJson(), "INVALID_PARAMETER_DEFAULTS", "defaultsJson must be valid JSON."));
        entity.setEnabled(command.enabled() == null || command.enabled());
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        return toTemplateView(templateRepository.save(entity));
    }

    @Transactional
    public ParameterTemplateView updateParameterTemplate(long templateId, SaveParameterTemplateCommand command) {
        ModelParameterTemplateEntity entity = requireTemplate(templateId);
        String templateCode = requireText(command.templateCode(), "INVALID_TEMPLATE_CODE", "templateCode is required.");
        if (templateRepository.existsByTemplateCodeAndIdNot(templateCode, templateId)) {
            throw new ConflictException("PARAMETER_TEMPLATE_CODE_CONFLICT", "A parameter template with this code already exists.");
        }
        entity.setTemplateCode(templateCode);
        entity.setName(requireText(command.name(), "INVALID_TEMPLATE_NAME", "name is required."));
        entity.setCapabilityCode(normalizeText(command.capabilityCode()));
        entity.setSchemaJson(requireJson(command.schemaJson(), "INVALID_PARAMETER_SCHEMA", "schemaJson must be valid JSON."));
        entity.setDefaultsJson(validateJson(command.defaultsJson(), "INVALID_PARAMETER_DEFAULTS", "defaultsJson must be valid JSON."));
        entity.setEnabled(command.enabled() == null || command.enabled());
        entity.setUpdatedAt(clock.instant());
        return toTemplateView(templateRepository.save(entity));
    }

    @Transactional
    public void deleteParameterTemplate(long templateId) {
        templateRepository.delete(requireTemplate(templateId));
    }

    @Transactional(readOnly = true)
    public ParameterPreviewView previewParameters(ParameterPreviewCommand command) {
        String schemaJson = command.schemaJson();
        String defaultsJson = null;
        if (command.templateId() != null) {
            ModelParameterTemplateEntity template = requireTemplate(command.templateId());
            schemaJson = template.getSchemaJson();
            defaultsJson = template.getDefaultsJson();
        } else if (StringUtils.hasText(command.templateCode())) {
            ModelParameterTemplateEntity template = templateRepository.findByTemplateCode(command.templateCode().trim())
                    .orElseThrow(() -> new NotFoundException("PARAMETER_TEMPLATE_NOT_FOUND", "Parameter template was not found."));
            schemaJson = template.getSchemaJson();
            defaultsJson = template.getDefaultsJson();
        }
        JsonNode parameters = command.parametersJson() == null || command.parametersJson().isBlank()
                ? objectMapper.createObjectNode()
                : readJson(command.parametersJson(), "INVALID_PARAMETERS_JSON", "parametersJson must be valid JSON.");
        if (!parameters.isObject()) {
            throw new ValidationException("INVALID_PARAMETERS_JSON", "parametersJson must be a JSON object.");
        }
        Map<String, Object> merged = new LinkedHashMap<>();
        if (defaultsJson != null) {
            JsonNode defaults = readJson(defaultsJson, "INVALID_PARAMETER_DEFAULTS", "defaultsJson must be valid JSON.");
            if (defaults.isObject()) {
                defaults.properties().forEach(entry -> merged.put(entry.getKey(), entry.getValue()));
            }
        }
        parameters.properties().forEach(entry -> merged.put(entry.getKey(), entry.getValue()));
        List<ParameterIssue> issues = new ArrayList<>();
        if (StringUtils.hasText(schemaJson)) {
            JsonNode schema = readJson(schemaJson, "INVALID_PARAMETER_SCHEMA", "schemaJson must be valid JSON.");
            validateAgainstSchema(schema, parameters, issues);
        }
        String normalized = writeJson(merged);
        return new ParameterPreviewView(issues.isEmpty(), List.copyOf(issues), normalized);
    }

    @Transactional(readOnly = true)
    public SkuCoverageView skuCoverage(SkuCoverageCommand command) {
        AiModelEntity model = requireModel(command.modelId() == null ? -1 : command.modelId());
        List<ModelCapabilityEntity> capabilities = capabilityRepository.findByModelIdOrderBySortOrderAscIdAsc(model.getId());
        Set<String> requested = new LinkedHashSet<>();
        if (command.capabilityCodes() != null) {
            for (String code : command.capabilityCodes()) {
                if (StringUtils.hasText(code)) {
                    requested.add(code.trim());
                }
            }
        }
        if (requested.isEmpty()) {
            capabilities.forEach(capability -> requested.add(capability.getCapabilityCode()));
            if (requested.isEmpty()) {
                requested.add(model.getCapability());
            }
        }
        List<String> covered = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        List<String> conflicts = new ArrayList<>();
        Map<String, String> generateModes = new LinkedHashMap<>();
        for (String code : requested) {
            ModelCapabilityEntity capability = capabilities.stream()
                    .filter(candidate -> candidate.getCapabilityCode().equals(code))
                    .findFirst().orElse(null);
            if (capability == null || !StringUtils.hasText(capability.getDefinitionJson())) {
                missing.add(code);
            } else {
                covered.add(code);
                String mode = normalizeText(capability.getGenerateMode());
                if (mode != null) {
                    if (generateModes.containsKey(mode) && !generateModes.get(mode).equals(code)) {
                        conflicts.add("DUPLICATE_GENERATE_MODE:" + mode);
                    }
                    generateModes.putIfAbsent(mode, code);
                }
            }
        }
        if (!StringUtils.hasText(command.billingRuleJson())) {
            missing.addAll(covered);
        } else {
            JsonNode billing = readJson(command.billingRuleJson(), "INVALID_BILLING_RULE", "billingRuleJson must be valid JSON.");
            if (!billing.isObject() && !billing.isArray()) {
                throw new ValidationException("INVALID_BILLING_RULE", "billingRuleJson must be a JSON object or array.");
            }
        }
        return new SkuCoverageView(model.getId(), requested.size(), List.copyOf(covered), List.copyOf(missing), conflicts.stream().distinct().toList());
    }

    @Transactional(readOnly = true)
    public PageResult<RealModelGroupView> realModelOverview(String keyword, int page, int size) {
        PageRequest pageRequest = ModelPaging.of(page, size);
        String normalizedKeyword = StringUtils.hasText(keyword) ? keyword.trim().toLowerCase() : null;
        List<AiModelEntity> models = modelRepository.findAllByOrderByIdAsc();
        Map<Long, ModelProviderEntity> providers = new LinkedHashMap<>();
        providerRepository.findAllById(models.stream().map(AiModelEntity::getProviderId).collect(java.util.stream.Collectors.toSet()))
                .forEach(provider -> providers.put(provider.getId(), provider));
        Map<String, List<AiModelEntity>> grouped = new LinkedHashMap<>();
        for (AiModelEntity model : models) {
            if (normalizedKeyword != null
                    && !model.getModelCode().toLowerCase().contains(normalizedKeyword)
                    && !model.getDisplayName().toLowerCase().contains(normalizedKeyword)) {
                continue;
            }
            grouped.computeIfAbsent(model.getModelCode(), key -> new ArrayList<>()).add(model);
        }
        List<RealModelGroupView> groups = new ArrayList<>();
        for (Map.Entry<String, List<AiModelEntity>> entry : grouped.entrySet()) {
            List<RealModelEntryView> entries = new ArrayList<>();
            for (AiModelEntity model : entry.getValue()) {
                ModelProviderEntity provider = providers.get(model.getProviderId());
                long activeChannels = channelRepository.findByModelId(model.getId()).stream()
                        .filter(ModelChannelEntity::isEnabled).count();
                entries.add(new RealModelEntryView(
                        model.getId(),
                        provider == null ? "" : provider.getCode(),
                        provider == null ? "" : provider.getDisplayName(),
                        model.getDisplayName(),
                        model.getCapability(),
                        model.isEnabled(),
                        model.getLifecycleStatus(),
                        activeChannels));
            }
            AiModelEntity first = entry.getValue().get(0);
            groups.add(new RealModelGroupView(entry.getKey(), first.getDisplayName(), first.getCapability(), entries));
        }
        int from = Math.min(page * size, groups.size());
        int to = Math.min(from + size, groups.size());
        return new PageResult<>(groups.subList(from, to), page, size, groups.size());
    }

    @Transactional(readOnly = true)
    public List<ProtocolOptionView> protocolOptions(String modelType) {
        List<ProtocolOptionView> options = List.of(
                new ProtocolOptionView("openai-chat", "TEXT", "OpenAI-compatible chat completions"),
                new ProtocolOptionView("openai-responses", "TEXT", "OpenAI-compatible responses API"),
                new ProtocolOptionView("anthropic-messages", "TEXT", "Anthropic messages API"),
                new ProtocolOptionView("gemini-generate-content", "TEXT", "Gemini generate content API"),
                new ProtocolOptionView("openai-images", "IMAGE", "OpenAI-compatible image generation"),
                new ProtocolOptionView("gemini-image", "IMAGE", "Gemini image generation"),
                new ProtocolOptionView("generic-video", "VIDEO", "Generic video generation protocol"),
                new ProtocolOptionView("openai-audio", "AUDIO", "OpenAI-compatible audio protocol"),
                new ProtocolOptionView("generic-audio", "AUDIO", "Generic audio generation protocol"));
        if (!StringUtils.hasText(modelType)) {
            return options;
        }
        String normalized = modelType.trim().toUpperCase();
        return options.stream().filter(option -> option.modelType().equals(normalized)).toList();
    }

    private void verifyAliasTarget(long modelId, String capabilityCode, String bindingCode) {
        if (!StringUtils.hasText(capabilityCode)) {
            return;
        }
        String normalized = capabilityCode.trim();
        if (!capabilityRepository.existsByModelIdAndCapabilityCode(modelId, normalized)) {
            throw new ValidationException("ALIAS_CAPABILITY_NOT_FOUND", "The alias target capability does not exist.");
        }
        if (StringUtils.hasText(bindingCode)
                && !bindingRepository.existsByModelIdAndCapabilityCodeAndBindingCode(modelId, normalized, bindingCode.trim())) {
            throw new ValidationException("ALIAS_BINDING_NOT_FOUND", "The alias target protocol binding does not exist.");
        }
    }

    private AiModelEntity requireModel(long modelId) {
        return modelRepository.findById(modelId)
                .orElseThrow(() -> new NotFoundException("MODEL_NOT_FOUND", "Model was not found."));
    }

    private ModelParameterTemplateEntity requireTemplate(long templateId) {
        return templateRepository.findById(templateId)
                .orElseThrow(() -> new NotFoundException("PARAMETER_TEMPLATE_NOT_FOUND", "Parameter template was not found."));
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

    private String validateJson(String value, String code, String message) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        readJson(value, code, message);
        return value.trim();
    }

    private String requireJson(String value, String code, String message) {
        if (!StringUtils.hasText(value)) {
            throw new ValidationException(code, message);
        }
        readJson(value, code, message);
        return value.trim();
    }

    private JsonNode readJson(String value, String code, String message) {
        try {
            return objectMapper.readTree(value);
        } catch (JacksonException exception) {
            throw new ValidationException(code, message);
        }
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new ValidationException("INVALID_PARAMETERS_JSON", "Parameters cannot be serialized as JSON.");
        }
    }

    private void validateAgainstSchema(JsonNode schema, JsonNode parameters, List<ParameterIssue> issues) {
        if (!schema.isObject()) {
            return;
        }
        JsonNode required = schema.get("required");
        if (required != null && required.isArray()) {
            for (JsonNode field : required) {
                String name = field.asString();
                if (!parameters.has(name) || parameters.get(name).isNull()) {
                    issues.add(new ParameterIssue(name, "Field is required."));
                }
            }
        }
        JsonNode properties = schema.get("properties");
        if (properties == null || !properties.isObject()) {
            return;
        }
        for (Map.Entry<String, JsonNode> entry : properties.properties()) {
            JsonNode value = parameters.get(entry.getKey());
            if (value == null || value.isNull()) {
                continue;
            }
            JsonNode definition = entry.getValue();
            String type = definition.has("type") ? definition.get("type").asString() : null;
            if (type != null && !matchesType(type, value)) {
                issues.add(new ParameterIssue(entry.getKey(), "Expected type " + type + "."));
            }
            JsonNode allowed = definition.get("enum");
            if (allowed != null && allowed.isArray()) {
                boolean matched = false;
                for (JsonNode option : allowed) {
                    if (option.equals(value)) {
                        matched = true;
                        break;
                    }
                }
                if (!matched) {
                    issues.add(new ParameterIssue(entry.getKey(), "Value is not one of the allowed values."));
                }
            }
            if (value.isNumber()) {
                JsonNode minimum = definition.get("minimum");
                if (minimum != null && value.decimalValue().compareTo(minimum.decimalValue()) < 0) {
                    issues.add(new ParameterIssue(entry.getKey(), "Value is below the minimum."));
                }
                JsonNode maximum = definition.get("maximum");
                if (maximum != null && value.decimalValue().compareTo(maximum.decimalValue()) > 0) {
                    issues.add(new ParameterIssue(entry.getKey(), "Value exceeds the maximum."));
                }
            }
        }
    }

    private static boolean matchesType(String type, JsonNode value) {
        return switch (type) {
            case "string" -> value.isString();
            case "number" -> value.isNumber();
            case "integer" -> value.isIntegralNumber();
            case "boolean" -> value.isBoolean();
            case "array" -> value.isArray();
            case "object" -> value.isObject();
            default -> true;
        };
    }

    private static CapabilityView toCapabilityView(ModelCapabilityEntity entity) {
        return new CapabilityView(entity.getId(), entity.getModelId(), entity.getCapabilityCode(),
                entity.getGenerateMode(), entity.getDefinitionJson(), entity.getSortOrder(),
                entity.getCreatedAt(), entity.getUpdatedAt());
    }

    private static ProtocolBindingView toBindingView(ModelProtocolBindingEntity entity) {
        return new ProtocolBindingView(entity.getId(), entity.getModelId(), entity.getCapabilityCode(),
                entity.getBindingCode(), entity.getProtocol(), entity.getDefinitionJson(),
                entity.getSortOrder(), entity.getCreatedAt(), entity.getUpdatedAt());
    }

    private static ModelAliasView toAliasView(ModelAliasEntity entity) {
        return new ModelAliasView(entity.getId(), entity.getLegacyModelId(), entity.getLegacyModelCode(),
                entity.getModelId(), entity.getCapabilityCode(), entity.getBindingCode(),
                entity.getCreatedAt(), entity.getUpdatedAt());
    }

    private static ModelConnectionView toConnectionView(ModelConnectionEntity entity) {
        return new ModelConnectionView(entity.getId(), entity.getModelId(), entity.getRevision(),
                entity.getBaseUrl(), entity.getCredentialHint(), entity.getCredentialRef(),
                entity.getCreatedAt(), entity.getUpdatedAt());
    }

    private static ParameterTemplateView toTemplateView(ModelParameterTemplateEntity entity) {
        return new ParameterTemplateView(entity.getId(), entity.getTemplateCode(), entity.getName(),
                entity.getCapabilityCode(), entity.getSchemaJson(), entity.getDefaultsJson(),
                entity.isEnabled(), entity.getCreatedAt(), entity.getUpdatedAt());
    }

    public record CapabilityView(long id, long modelId, String capabilityCode, String generateMode,
                                 String definitionJson, int sortOrder, Instant createdAt, Instant updatedAt) {
    }

    public record ProtocolBindingView(long id, long modelId, String capabilityCode, String bindingCode,
                                      String protocol, String definitionJson, int sortOrder,
                                      Instant createdAt, Instant updatedAt) {
    }

    public record ModelAliasView(long id, Long legacyModelId, String legacyModelCode, long modelId,
                                 String capabilityCode, String bindingCode, Instant createdAt, Instant updatedAt) {
    }

    public record ModelConnectionView(long id, long modelId, int revision, String baseUrl,
                                      String credentialHint, String credentialRef,
                                      Instant createdAt, Instant updatedAt) {
    }

    public record ParameterTemplateView(long id, String templateCode, String name, String capabilityCode,
                                        String schemaJson, String defaultsJson, boolean enabled,
                                        Instant createdAt, Instant updatedAt) {
    }

    public record ParameterIssue(String field, String message) {
    }

    public record ParameterPreviewView(boolean valid, List<ParameterIssue> issues, String normalizedJson) {
    }

    public record SkuCoverageView(long modelId, int checkedCombinations, List<String> covered,
                                  List<String> missing, List<String> conflicts) {
    }

    public record RealModelEntryView(long modelId, String providerCode, String providerDisplayName,
                                     String displayName, String capability, boolean enabled,
                                     String lifecycleStatus, long activeChannels) {
    }

    public record RealModelGroupView(String realModelCode, String displayName, String capability,
                                     List<RealModelEntryView> models) {
    }

    public record ProtocolOptionView(String protocol, String modelType, String description) {
    }

    public record SaveCapabilityCommand(String capabilityCode, String generateMode, String definitionJson, Integer sortOrder) {
    }

    public record SaveProtocolBindingCommand(String capabilityCode, String bindingCode, String protocol,
                                             String definitionJson, Integer sortOrder) {
    }

    public record SaveAliasCommand(Long legacyModelId, String legacyModelCode, Long modelId,
                                   String capabilityCode, String bindingCode) {
    }

    public record SaveConnectionCommand(String baseUrl, String credentialHint, String credentialRef) {
    }

    public record SaveParameterTemplateCommand(String templateCode, String name, String capabilityCode,
                                               String schemaJson, String defaultsJson, Boolean enabled) {
    }

    public record ParameterPreviewCommand(Long templateId, String templateCode, String schemaJson,
                                          String parametersJson) {
    }

    public record SkuCoverageCommand(Long modelId, List<String> capabilityCodes, String billingRuleJson) {
    }
}
