package com.righthand.model.service;

import com.righthand.communal.page.PageResult;
import com.righthand.identity.service.IdentityService;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelAliasEntity;
import com.righthand.model.infrastructure.persistence.ModelAliasRepository;
import com.righthand.model.infrastructure.persistence.ModelBusinessBindingEntity;
import com.righthand.model.infrastructure.persistence.ModelBusinessBindingRepository;
import com.righthand.model.infrastructure.persistence.ModelCapabilityEntity;
import com.righthand.model.infrastructure.persistence.ModelCapabilityRepository;
import com.righthand.model.infrastructure.persistence.ModelChannelEntity;
import com.righthand.model.infrastructure.persistence.ModelChannelRepository;
import com.righthand.model.infrastructure.persistence.ModelFuncConfigEntity;
import com.righthand.model.infrastructure.persistence.ModelFuncConfigRepository;
import com.righthand.model.infrastructure.persistence.ModelMigrationEntity;
import com.righthand.model.infrastructure.persistence.ModelMigrationRepository;
import com.righthand.model.infrastructure.persistence.ModelOfficialRelaySelectionEntity;
import com.righthand.model.infrastructure.persistence.ModelOfficialRelaySelectionRepository;
import com.righthand.model.infrastructure.persistence.ModelPoolBindingEntity;
import com.righthand.model.infrastructure.persistence.ModelPoolBindingRepository;
import com.righthand.model.infrastructure.persistence.ModelProtocolBindingEntity;
import com.righthand.model.infrastructure.persistence.ModelProtocolBindingRepository;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

@Service
public class ModelMigrationService {
    private final ModelMigrationRepository migrationRepository;
    private final AiModelRepository modelRepository;
    private final ModelCapabilityRepository capabilityRepository;
    private final ModelProtocolBindingRepository bindingRepository;
    private final ModelAliasRepository aliasRepository;
    private final ModelBusinessBindingRepository businessBindingRepository;
    private final ModelPoolBindingRepository poolBindingRepository;
    private final ModelChannelRepository channelRepository;
    private final ModelOfficialRelaySelectionRepository relaySelectionRepository;
    private final ModelFuncConfigRepository funcConfigRepository;
    private final IdentityService identityService;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public ModelMigrationService(
            ModelMigrationRepository migrationRepository,
            AiModelRepository modelRepository,
            ModelCapabilityRepository capabilityRepository,
            ModelProtocolBindingRepository bindingRepository,
            ModelAliasRepository aliasRepository,
            ModelBusinessBindingRepository businessBindingRepository,
            ModelPoolBindingRepository poolBindingRepository,
            ModelChannelRepository channelRepository,
            ModelOfficialRelaySelectionRepository relaySelectionRepository,
            ModelFuncConfigRepository funcConfigRepository,
            IdentityService identityService,
            ObjectMapper objectMapper,
            Clock clock) {
        this.migrationRepository = migrationRepository;
        this.modelRepository = modelRepository;
        this.capabilityRepository = capabilityRepository;
        this.bindingRepository = bindingRepository;
        this.aliasRepository = aliasRepository;
        this.businessBindingRepository = businessBindingRepository;
        this.poolBindingRepository = poolBindingRepository;
        this.channelRepository = channelRepository;
        this.relaySelectionRepository = relaySelectionRepository;
        this.funcConfigRepository = funcConfigRepository;
        this.identityService = identityService;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResult<ModelMigrationView> listMigrations(int page, int size) {
        PageRequest pageRequest = ModelPaging.of(page, size);
        Page<ModelMigrationEntity> result = migrationRepository.findAllByOrderByIdDesc(pageRequest);
        return new PageResult<>(result.stream().map(ModelMigrationService::toView).toList(), page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public ModelMigrationView getMigration(long migrationId) {
        return toView(requireMigration(migrationId));
    }

    @Transactional(readOnly = true)
    public MigrationPreviewView preview() {
        List<AiModelEntity> models = modelRepository.findAllByOrderByIdAsc();
        List<MigrationPreviewItem> issues = new ArrayList<>();
        for (AiModelEntity model : models) {
            if (capabilityRepository.findByModelIdOrderBySortOrderAscIdAsc(model.getId()).isEmpty()) {
                issues.add(new MigrationPreviewItem("MISSING_CAPABILITIES", model.getId(), "Model has no capability definitions."));
            }
        }
        for (ModelAliasEntity alias : aliasRepository.findAll()) {
            if (modelRepository.findById(alias.getModelId()).isEmpty()) {
                issues.add(new MigrationPreviewItem("DANGLING_ALIAS", alias.getModelId(),
                        "Alias " + alias.getLegacyModelCode() + " references a missing model."));
            }
        }
        long retired = models.stream().filter(AiModelEntity::isRetired).count();
        return new MigrationPreviewView(models.size(), (int) retired, issues);
    }

    @Transactional
    public ModelMigrationView migrate(MigrationCommand command) {
        String requestKey = command.requestKey() == null ? "" : command.requestKey().trim();
        if (!StringUtils.hasText(requestKey) || requestKey.length() > 80) {
            throw new ValidationException("INVALID_REQUEST_KEY", "requestKey is required and must be at most 80 characters.");
        }
        if (command.sourceModelId() == null || command.targetModelId() == null
                || command.sourceModelId().equals(command.targetModelId())) {
            throw new ValidationException("INVALID_MIGRATION_TARGET", "sourceModelId and targetModelId must differ.");
        }
        String digest = sha256(command.sourceModelId() + ":" + command.targetModelId());
        ModelMigrationEntity existing = migrationRepository.findByRequestKey(requestKey).orElse(null);
        if (existing != null) {
            if (!digest.equals(existing.getRequestDigest())) {
                throw new ConflictException("MIGRATION_REQUEST_CONFLICT", "requestKey was already used for a different migration.");
            }
            return toView(existing);
        }
        AiModelEntity source = requireModel(command.sourceModelId());
        AiModelEntity target = requireModel(command.targetModelId());
        if (source.isRetired()) {
            throw new ConflictException("MODEL_ALREADY_RETIRED", "The source model is already retired.");
        }
        Instant now = clock.instant();
        String username = currentUsername();
        List<Long> createdCapabilityIds = new ArrayList<>();
        List<Long> createdBindingIds = new ArrayList<>();
        for (ModelCapabilityEntity capability : capabilityRepository.findByModelIdOrderBySortOrderAscIdAsc(source.getId())) {
            ModelCapabilityEntity match = capabilityRepository.findByModelIdAndCapabilityCode(target.getId(), capability.getCapabilityCode());
            if (match != null) {
                if (!Objects.equals(match.getGenerateMode(), capability.getGenerateMode())
                        || !Objects.equals(match.getDefinitionJson(), capability.getDefinitionJson())) {
                    throw new ConflictException("MIGRATION_CAPABILITY_CONFLICT",
                            "Target model already defines a different capability: " + capability.getCapabilityCode());
                }
                continue;
            }
            ModelCapabilityEntity copy = new ModelCapabilityEntity();
            copy.setModelId(target.getId());
            copy.setCapabilityCode(capability.getCapabilityCode());
            copy.setGenerateMode(capability.getGenerateMode());
            copy.setDefinitionJson(capability.getDefinitionJson());
            copy.setSortOrder(capability.getSortOrder());
            copy.setCreatedAt(now);
            copy.setUpdatedAt(now);
            createdCapabilityIds.add(capabilityRepository.save(copy).getId());
        }
        for (ModelProtocolBindingEntity binding : bindingRepository.findByModelIdOrderBySortOrderAscIdAsc(source.getId())) {
            ModelProtocolBindingEntity match = bindingRepository.findByModelIdAndCapabilityCodeAndBindingCode(
                    target.getId(), binding.getCapabilityCode(), binding.getBindingCode());
            if (match != null) {
                if (!Objects.equals(match.getProtocol(), binding.getProtocol())
                        || !Objects.equals(match.getDefinitionJson(), binding.getDefinitionJson())) {
                    throw new ConflictException("MIGRATION_BINDING_CONFLICT",
                            "Target model already defines a different protocol binding: " + binding.getBindingCode());
                }
                continue;
            }
            ModelProtocolBindingEntity copy = new ModelProtocolBindingEntity();
            copy.setModelId(target.getId());
            copy.setCapabilityCode(binding.getCapabilityCode());
            copy.setBindingCode(binding.getBindingCode());
            copy.setProtocol(binding.getProtocol());
            copy.setDefinitionJson(binding.getDefinitionJson());
            copy.setSortOrder(binding.getSortOrder());
            copy.setCreatedAt(now);
            copy.setUpdatedAt(now);
            createdBindingIds.add(bindingRepository.save(copy).getId());
        }
        List<Long> movedBusinessBindingIds = new ArrayList<>();
        for (ModelBusinessBindingEntity binding : businessBindingRepository.findByModelId(source.getId())) {
            if (businessBindingRepository.existsByFuncCodeAndModelIdAndCapabilityCode(
                    binding.getFuncCode(), target.getId(), binding.getCapabilityCode())) {
                continue;
            }
            binding.setModelId(target.getId());
            binding.setUpdatedAt(now);
            businessBindingRepository.save(binding);
            movedBusinessBindingIds.add(binding.getId());
        }
        List<Long> movedPoolBindingIds = new ArrayList<>();
        for (ModelPoolBindingEntity binding : poolBindingRepository.findByModelId(source.getId())) {
            if (poolBindingRepository.existsByPoolIdAndModelId(binding.getPoolId(), target.getId())) {
                continue;
            }
            binding.setModelId(target.getId());
            binding.setUpdatedAt(now);
            poolBindingRepository.save(binding);
            movedPoolBindingIds.add(binding.getId());
        }
        List<Long> movedChannelIds = new ArrayList<>();
        for (ModelChannelEntity channel : channelRepository.findByModelId(source.getId())) {
            channel.setModelId(target.getId());
            channel.setUpdatedAt(now);
            channelRepository.save(channel);
            movedChannelIds.add(channel.getId());
        }
        List<Long> movedAliasIds = new ArrayList<>();
        for (ModelAliasEntity alias : aliasRepository.findByModelId(source.getId())) {
            alias.setModelId(target.getId());
            alias.setUpdatedAt(now);
            aliasRepository.save(alias);
            movedAliasIds.add(alias.getId());
        }
        List<Long> movedSelectionIds = new ArrayList<>();
        for (ModelOfficialRelaySelectionEntity selection : relaySelectionRepository.findByModelId(source.getId())) {
            if (relaySelectionRepository.findByProviderIdAndModelId(selection.getProviderId(), target.getId()).isPresent()) {
                continue;
            }
            selection.setModelId(target.getId());
            selection.setVersion(selection.getVersion() + 1);
            selection.setUpdatedBy(username);
            selection.setUpdatedAt(now);
            relaySelectionRepository.save(selection);
            movedSelectionIds.add(selection.getId());
        }
        List<Long> createdAliasIds = new ArrayList<>();
        if (aliasRepository.findByLegacyModelCode(source.getModelCode()).isEmpty()) {
            ModelAliasEntity alias = new ModelAliasEntity();
            alias.setLegacyModelCode(source.getModelCode());
            alias.setModelId(target.getId());
            alias.setCreatedAt(now);
            alias.setUpdatedAt(now);
            createdAliasIds.add(aliasRepository.save(alias).getId());
        }
        List<FunctionRewrite> rewrites = new ArrayList<>();
        for (ModelFuncConfigEntity config : funcConfigRepository.findAll()) {
            String before = config.getModelIdsJson();
            String after = rewriteModelIds(before, source.getId(), target.getId());
            if (!before.equals(after)) {
                config.setModelIdsJson(after);
                config.setUpdatedAt(now);
                funcConfigRepository.save(config);
                rewrites.add(new FunctionRewrite(config.getId(), before, after));
            }
        }
        source.retire("MIGRATED_TO:" + target.getId(), now);
        modelRepository.save(source);

        ObjectNode beforeJson = objectMapper.createObjectNode();
        putLongArray(beforeJson, "createdCapabilityIds", createdCapabilityIds);
        putLongArray(beforeJson, "createdBindingIds", createdBindingIds);
        putLongArray(beforeJson, "movedBusinessBindingIds", movedBusinessBindingIds);
        putLongArray(beforeJson, "movedPoolBindingIds", movedPoolBindingIds);
        putLongArray(beforeJson, "movedChannelIds", movedChannelIds);
        putLongArray(beforeJson, "movedAliasIds", movedAliasIds);
        putLongArray(beforeJson, "movedSelectionIds", movedSelectionIds);
        putLongArray(beforeJson, "createdAliasIds", createdAliasIds);
        ArrayNode rewriteNodes = beforeJson.putArray("functionRewrites");
        for (FunctionRewrite rewrite : rewrites) {
            ObjectNode node = rewriteNodes.addObject();
            node.put("funcConfigId", rewrite.funcConfigId());
            node.put("before", rewrite.before());
            node.put("after", rewrite.after());
        }
        ObjectNode afterJson = objectMapper.createObjectNode();
        afterJson.put("sourceModelId", source.getId());
        afterJson.put("targetModelId", target.getId());
        afterJson.put("capabilityCount", createdCapabilityIds.size());
        afterJson.put("bindingCount", createdBindingIds.size());

        ModelMigrationEntity migration = new ModelMigrationEntity();
        migration.setRequestKey(requestKey);
        migration.setRequestDigest(digest);
        migration.setStatus("APPLIED");
        migration.setAffectedModels(2);
        migration.setSourceModelId(source.getId());
        migration.setTargetModelId(target.getId());
        migration.setBeforeJson(objectMapper.writeValueAsString(beforeJson));
        migration.setAfterJson(objectMapper.writeValueAsString(afterJson));
        migration.setCreatedBy(username);
        migration.setCreatedAt(now);
        migration.setUpdatedAt(now);
        return toView(migrationRepository.save(migration));
    }

    @Transactional
    public ModelMigrationView rollback(long migrationId) {
        ModelMigrationEntity migration = requireMigration(migrationId);
        if (!"APPLIED".equals(migration.getStatus())) {
            throw new ConflictException("MIGRATION_NOT_ROLLBACKABLE", "The migration is not in an applied state.");
        }
        if (migration.getSourceModelId() == null || migration.getTargetModelId() == null) {
            throw new ConflictException("MIGRATION_NOT_ROLLBACKABLE", "The migration has no rollback journal.");
        }
        JsonNode journal = objectMapper.readTree(migration.getBeforeJson());
        Instant now = clock.instant();
        for (long id : longArray(journal, "createdCapabilityIds")) {
            capabilityRepository.findById(id).ifPresent(capabilityRepository::delete);
        }
        for (long id : longArray(journal, "createdBindingIds")) {
            bindingRepository.findById(id).ifPresent(bindingRepository::delete);
        }
        for (long id : longArray(journal, "createdAliasIds")) {
            aliasRepository.findById(id).ifPresent(aliasRepository::delete);
        }
        for (long id : longArray(journal, "movedBusinessBindingIds")) {
            businessBindingRepository.findById(id).ifPresent(binding -> {
                binding.setModelId(migration.getSourceModelId());
                binding.setUpdatedAt(now);
                businessBindingRepository.save(binding);
            });
        }
        for (long id : longArray(journal, "movedPoolBindingIds")) {
            poolBindingRepository.findById(id).ifPresent(binding -> {
                binding.setModelId(migration.getSourceModelId());
                binding.setUpdatedAt(now);
                poolBindingRepository.save(binding);
            });
        }
        for (long id : longArray(journal, "movedChannelIds")) {
            channelRepository.findById(id).ifPresent(channel -> {
                channel.setModelId(migration.getSourceModelId());
                channel.setUpdatedAt(now);
                channelRepository.save(channel);
            });
        }
        for (long id : longArray(journal, "movedAliasIds")) {
            aliasRepository.findById(id).ifPresent(alias -> {
                alias.setModelId(migration.getSourceModelId());
                alias.setUpdatedAt(now);
                aliasRepository.save(alias);
            });
        }
        for (long id : longArray(journal, "movedSelectionIds")) {
            relaySelectionRepository.findById(id).ifPresent(selection -> {
                selection.setModelId(migration.getSourceModelId());
                selection.setVersion(selection.getVersion() + 1);
                selection.setUpdatedAt(now);
                relaySelectionRepository.save(selection);
            });
        }
        JsonNode rewrites = journal.get("functionRewrites");
        if (rewrites != null && rewrites.isArray()) {
            for (JsonNode rewrite : rewrites) {
                long funcConfigId = rewrite.get("funcConfigId").longValue();
                funcConfigRepository.findById(funcConfigId).ifPresent(config -> {
                    config.setModelIdsJson(rewrite.get("before").asString());
                    config.setUpdatedAt(now);
                    funcConfigRepository.save(config);
                });
            }
        }
        modelRepository.findById(migration.getSourceModelId()).ifPresent(source -> {
            source.restore(now);
            modelRepository.save(source);
        });
        migration.setStatus("ROLLED_BACK");
        migration.setUpdatedAt(now);
        return toView(migrationRepository.save(migration));
    }

    @Transactional(readOnly = true)
    public PageResult<ModelReferenceView> references(ReferenceQueryCommand command) {
        PageRequest pageRequest = ModelPaging.of(command.page(), command.size());
        List<Long> modelIds = command.modelIds();
        String capabilityCode = StringUtils.hasText(command.capabilityCode()) ? command.capabilityCode().trim() : null;
        List<ModelReferenceView> rows = new ArrayList<>();
        for (ModelBusinessBindingEntity binding : businessBindingRepository.findAll()) {
            if (!matchesModel(modelIds, binding.getModelId()) || !matchesCapability(capabilityCode, binding.getCapabilityCode())) {
                continue;
            }
            rows.add(new ModelReferenceView("BUSINESS_BINDING", binding.getId(), binding.getModelId(),
                    binding.getFuncCode(), binding.getCapabilityCode(), "Function " + binding.getFuncCode()));
        }
        for (ModelPoolBindingEntity binding : poolBindingRepository.findAll()) {
            if (!matchesModel(modelIds, binding.getModelId()) || !matchesCapability(capabilityCode, binding.getCapabilityCode())) {
                continue;
            }
            rows.add(new ModelReferenceView("POOL_BINDING", binding.getId(), binding.getModelId(),
                    "pool-" + binding.getPoolId(), binding.getCapabilityCode(), "Model pool " + binding.getPoolId()));
        }
        for (ModelAliasEntity alias : aliasRepository.findAll()) {
            if (!matchesModel(modelIds, alias.getModelId()) || !matchesCapability(capabilityCode, alias.getCapabilityCode())) {
                continue;
            }
            rows.add(new ModelReferenceView("ALIAS", alias.getId(), alias.getModelId(),
                    alias.getLegacyModelCode(), alias.getCapabilityCode(), "Legacy model code " + alias.getLegacyModelCode()));
        }
        for (ModelChannelEntity channel : channelRepository.findAll()) {
            if (!matchesModel(modelIds, channel.getModelId()) || !matchesCapability(capabilityCode, null)) {
                continue;
            }
            rows.add(new ModelReferenceView("CHANNEL", channel.getId(), channel.getModelId(),
                    channel.getName(), null, "Channel " + channel.getName()));
        }
        for (ModelOfficialRelaySelectionEntity selection : relaySelectionRepository.findAll()) {
            if (!matchesModel(modelIds, selection.getModelId()) || !matchesCapability(capabilityCode, null)) {
                continue;
            }
            rows.add(new ModelReferenceView("RELAY_SELECTION", selection.getId(), selection.getModelId(),
                    "provider-" + selection.getProviderId(), null, "Official relay selection"));
        }
        for (ModelFuncConfigEntity config : funcConfigRepository.findAll()) {
            if (capabilityCode != null || modelIds == null || !containsModelId(config.getModelIdsJson(), modelIds)) {
                continue;
            }
            for (long modelId : modelIds) {
                if (containsModelId(config.getModelIdsJson(), List.of(modelId))) {
                    rows.add(new ModelReferenceView("FUNCTION_CONFIG", config.getId(), modelId,
                            config.getFuncCode(), null, "Function config " + config.getFuncName()));
                }
            }
        }
        int from = Math.min(command.page() * command.size(), rows.size());
        int to = Math.min(from + command.size(), rows.size());
        return new PageResult<>(rows.subList(from, to), command.page(), command.size(), rows.size());
    }

    @Transactional(readOnly = true)
    public ModelImpactView impact(long modelId) {
        AiModelEntity model = requireModel(modelId);
        int capabilities = (int) capabilityRepository.countByModelId(modelId);
        int bindings = (int) bindingRepository.countByModelId(modelId);
        int aliases = (int) aliasRepository.countByModelId(modelId);
        int businessBindings = (int) businessBindingRepository.countByModelId(modelId);
        int poolBindings = poolBindingRepository.findByModelId(modelId).size();
        int channels = channelRepository.findByModelId(modelId).size();
        int relaySelections = (int) relaySelectionRepository.countByModelId(modelId);
        int functionConfigs = 0;
        for (ModelFuncConfigEntity config : funcConfigRepository.findAll()) {
            if (containsModelId(config.getModelIdsJson(), List.of(modelId))) {
                functionConfigs++;
            }
        }
        List<String> types = new ArrayList<>();
        if (businessBindings > 0) types.add("BUSINESS_BINDING");
        if (poolBindings > 0) types.add("POOL_BINDING");
        if (aliases > 0) types.add("ALIAS");
        if (channels > 0) types.add("CHANNEL");
        if (relaySelections > 0) types.add("RELAY_SELECTION");
        if (functionConfigs > 0) types.add("FUNCTION_CONFIG");
        return new ModelImpactView(modelId, model.getModelCode(), capabilities, bindings, aliases,
                businessBindings, poolBindings, channels, relaySelections, functionConfigs,
                !types.isEmpty(), types, model.isRetired());
    }

    @Transactional
    public ModelImpactView retire(long modelId, RetireCommand command) {
        AiModelEntity model = requireModel(modelId);
        if (model.isRetired()) {
            throw new ConflictException("MODEL_ALREADY_RETIRED", "The model is already retired.");
        }
        ModelImpactView impact = impact(modelId);
        if (impact.referenced() && !command.force()) {
            throw new ConflictException("MODEL_HAS_ACTIVE_REFERENCES",
                    "The model is still referenced; pass force=true to retire it anyway.");
        }
        String reason = StringUtils.hasText(command.reason()) ? command.reason().trim() : "RETIRED";
        Instant now = clock.instant();
        model.retire(reason, now);
        model.changeEnabled(false, now);
        modelRepository.save(model);
        for (ModelChannelEntity channel : channelRepository.findByModelId(modelId)) {
            channel.setEnabled(false);
            channel.setUpdatedAt(now);
            channelRepository.save(channel);
        }
        return impact(modelId);
    }

    private static boolean matchesModel(List<Long> modelIds, long modelId) {
        return modelIds == null || modelIds.isEmpty() || modelIds.contains(modelId);
    }

    private static boolean matchesCapability(String requested, String actual) {
        return requested == null || requested.equals(actual);
    }

    private static boolean containsModelId(String json, List<Long> modelIds) {
        if (!StringUtils.hasText(json)) {
            return false;
        }
        for (Long modelId : modelIds) {
            if (json.matches(".*\\b" + modelId + "\\b.*")) {
                return true;
            }
        }
        return false;
    }

    private String rewriteModelIds(String json, long from, long to) {
        if (!StringUtils.hasText(json)) {
            return json;
        }
        try {
            JsonNode node = objectMapper.readTree(json);
            if (!node.isArray()) {
                return json;
            }
            ArrayNode replaced = objectMapper.createArrayNode();
            boolean changed = false;
            for (JsonNode item : node) {
                long value = item.longValue();
                if (value == from) {
                    replaced.add(to);
                    changed = true;
                } else {
                    replaced.add(value);
                }
            }
            return changed ? objectMapper.writeValueAsString(replaced) : json;
        } catch (JacksonException exception) {
            return json;
        }
    }

    private static void putLongArray(ObjectNode node, String name, List<Long> values) {
        ArrayNode array = node.putArray(name);
        values.forEach(array::add);
    }

    private static List<Long> longArray(JsonNode node, String name) {
        JsonNode array = node.get(name);
        List<Long> values = new ArrayList<>();
        if (array != null && array.isArray()) {
            for (JsonNode item : array) {
                values.add(item.longValue());
            }
        }
        return values;
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }

    private String currentUsername() {
        return identityService.currentPrincipal().username();
    }

    private AiModelEntity requireModel(long modelId) {
        return modelRepository.findById(modelId)
                .orElseThrow(() -> new NotFoundException("MODEL_NOT_FOUND", "Model was not found."));
    }

    private ModelMigrationEntity requireMigration(long migrationId) {
        return migrationRepository.findById(migrationId)
                .orElseThrow(() -> new NotFoundException("MODEL_MIGRATION_NOT_FOUND", "Model migration was not found."));
    }

    private static ModelMigrationView toView(ModelMigrationEntity entity) {
        return new ModelMigrationView(entity.getId(), entity.getRequestKey(), entity.getStatus(),
                entity.getAffectedModels(), entity.getSourceModelId(), entity.getTargetModelId(),
                entity.getBeforeJson(), entity.getAfterJson(), entity.getCreatedBy(),
                entity.getCreatedAt(), entity.getUpdatedAt());
    }

    public record ModelMigrationView(long id, String requestKey, String status, int affectedModels,
                                     Long sourceModelId, Long targetModelId, String beforeJson,
                                     String afterJson, String createdBy, Instant createdAt, Instant updatedAt) {
    }

    public record MigrationPreviewItem(String type, long modelId, String message) {
    }

    public record MigrationPreviewView(int totalModels, int retiredModels, List<MigrationPreviewItem> issues) {
    }

    public record ModelReferenceView(String referenceType, long referenceId, long modelId,
                                     String name, String capabilityCode, String detail) {
    }

    public record ModelImpactView(long modelId, String modelCode, int capabilityCount,
                                  int protocolBindingCount, int aliasCount, int businessBindingCount,
                                  int poolBindingCount, int channelCount, int relaySelectionCount,
                                  int functionConfigCount, boolean referenced, List<String> referenceTypes,
                                  boolean retired) {
    }

    public record MigrationCommand(String requestKey, Long sourceModelId, Long targetModelId) {
    }

    public record ReferenceQueryCommand(List<Long> modelIds, String capabilityCode, int page, int size) {
    }

    public record RetireCommand(String reason, boolean force) {
    }

    private record FunctionRewrite(long funcConfigId, String before, String after) {
    }
}
