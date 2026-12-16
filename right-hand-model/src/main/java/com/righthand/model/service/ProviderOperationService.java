package com.righthand.model.service;

import com.righthand.communal.page.PageResult;
import com.righthand.identity.service.IdentityService;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelBalanceSnapshotEntity;
import com.righthand.model.infrastructure.persistence.ModelBalanceSnapshotRepository;
import com.righthand.model.infrastructure.persistence.ModelChannelRepository;
import com.righthand.model.infrastructure.persistence.ModelNewApiAccountEntity;
import com.righthand.model.infrastructure.persistence.ModelNewApiAccountRepository;
import com.righthand.model.infrastructure.persistence.ModelNewApiCatalogEntity;
import com.righthand.model.infrastructure.persistence.ModelNewApiCatalogRepository;
import com.righthand.model.infrastructure.persistence.ModelNewApiTokenEntity;
import com.righthand.model.infrastructure.persistence.ModelNewApiTokenRepository;
import com.righthand.model.infrastructure.persistence.ModelOfficialRelayCredentialEntity;
import com.righthand.model.infrastructure.persistence.ModelOfficialRelayCredentialRepository;
import com.righthand.model.infrastructure.persistence.ModelOfficialRelaySelectionEntity;
import com.righthand.model.infrastructure.persistence.ModelOfficialRelaySelectionRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderTaskEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderTaskRepository;
import com.righthand.model.infrastructure.persistence.ModelRequestLogEntity;
import com.righthand.model.infrastructure.persistence.ModelRequestLogRepository;
import com.righthand.model.infrastructure.persistence.ModelSettingEntity;
import com.righthand.model.infrastructure.persistence.ModelSettingRepository;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.math.BigDecimal;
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
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.JsonNode;

@Service
public class ProviderOperationService {
    private final ModelProviderRepository providerRepository;
    private final AiModelRepository modelRepository;
    private final ModelChannelRepository channelRepository;
    private final ModelSettingRepository settingRepository;
    private final ModelBalanceSnapshotRepository snapshotRepository;
    private final ModelProviderTaskRepository taskRepository;
    private final ModelOfficialRelayCredentialRepository relayCredentialRepository;
    private final ModelOfficialRelaySelectionRepository relaySelectionRepository;
    private final ModelNewApiAccountRepository newApiAccountRepository;
    private final ModelNewApiTokenRepository newApiTokenRepository;
    private final ModelNewApiCatalogRepository newApiCatalogRepository;
    private final ModelRequestLogRepository requestLogRepository;
    private final IdentityService identityService;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public ProviderOperationService(
            ModelProviderRepository providerRepository,
            AiModelRepository modelRepository,
            ModelChannelRepository channelRepository,
            ModelSettingRepository settingRepository,
            ModelBalanceSnapshotRepository snapshotRepository,
            ModelProviderTaskRepository taskRepository,
            ModelOfficialRelayCredentialRepository relayCredentialRepository,
            ModelOfficialRelaySelectionRepository relaySelectionRepository,
            ModelNewApiAccountRepository newApiAccountRepository,
            ModelNewApiTokenRepository newApiTokenRepository,
            ModelNewApiCatalogRepository newApiCatalogRepository,
            ModelRequestLogRepository requestLogRepository,
            IdentityService identityService,
            ObjectMapper objectMapper,
            Clock clock) {
        this.providerRepository = providerRepository;
        this.modelRepository = modelRepository;
        this.channelRepository = channelRepository;
        this.settingRepository = settingRepository;
        this.snapshotRepository = snapshotRepository;
        this.taskRepository = taskRepository;
        this.relayCredentialRepository = relayCredentialRepository;
        this.relaySelectionRepository = relaySelectionRepository;
        this.newApiAccountRepository = newApiAccountRepository;
        this.newApiTokenRepository = newApiTokenRepository;
        this.newApiCatalogRepository = newApiCatalogRepository;
        this.requestLogRepository = requestLogRepository;
        this.identityService = identityService;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public ProviderManagementSummaryView managementSummary() {
        List<ModelProviderEntity> providers = providerRepository.findAll();
        List<ProviderSummaryView> items = new ArrayList<>();
        int enabledProviders = 0;
        int totalModels = 0;
        int enabledModels = 0;
        for (ModelProviderEntity provider : providers) {
            if (provider.isEnabled()) {
                enabledProviders++;
            }
            List<AiModelEntity> models = modelRepository.findByProviderIdOrderByIdAsc(provider.getId());
            int providerEnabledModels = (int) models.stream().filter(AiModelEntity::isEnabled).count();
            totalModels += models.size();
            enabledModels += providerEnabledModels;
            items.add(new ProviderSummaryView(provider.getId(), provider.getCode(), provider.getDisplayName(),
                    provider.getProtocol(), provider.isEnabled(), models.size(), providerEnabledModels,
                    channelRepository.countByProviderId(provider.getId())));
        }
        return new ProviderManagementSummaryView(providers.size(), enabledProviders, totalModels, enabledModels,
                channelRepository.count(), items);
    }

    @Transactional
    public ProviderStatusView changeProviderStatus(long providerId, boolean enabled) {
        ModelProviderEntity provider = requireProvider(providerId);
        Instant now = clock.instant();
        provider.update(provider.getCode(), provider.getDisplayName(), provider.getProtocol(), provider.getBaseUrl(),
                provider.getApiKeyEnv(), enabled, now);
        providerRepository.save(provider);
        return new ProviderStatusView(provider.getId(), provider.isEnabled(), provider.getUpdatedAt());
    }

    @Transactional
    public void deleteProvider(long providerId) {
        ModelProviderEntity provider = requireProvider(providerId);
        boolean inUse = modelRepository.countByProviderId(providerId) > 0
                || channelRepository.countByProviderId(providerId) > 0
                || relayCredentialRepository.findByProviderId(providerId).isPresent()
                || newApiAccountRepository.findByProviderId(providerId).isPresent()
                || snapshotRepository.findFirstByProviderIdOrderByCheckedAtDescIdDesc(providerId).isPresent()
                || settingRepository.findBySettingKey("official-relay.connection." + providerId).isPresent();
        if (inUse) {
            throw new ConflictException("MODEL_PROVIDER_IN_USE",
                    "The model provider still has models, channels or integration configuration.");
        }
        providerRepository.delete(provider);
    }

    @Transactional(readOnly = true)
    public OperationsCapabilitiesView operationsCapabilities(long providerId) {
        ModelProviderEntity provider = requireProvider(providerId);
        return new OperationsCapabilitiesView(provider.getId(), provider.getCode(), provider.getProtocol(),
                List.of("BALANCE", "TASKS"), true, true, true,
                "Local persisted snapshot implementation; no upstream HTTP call is made.");
    }

    @Transactional(readOnly = true)
    public OperationBalanceView operationsBalance(long providerId, Long startTime, Long endTime) {
        requireProvider(providerId);
        List<ModelBalanceSnapshotEntity> snapshots = snapshotRepository.findByProviderIdOrderByCheckedAtDescIdDesc(providerId);
        List<BalanceSnapshotOperationView> items = snapshots.stream()
                .filter(snapshot -> startTime == null || snapshot.getCheckedAt().toEpochMilli() >= startTime)
                .filter(snapshot -> endTime == null || snapshot.getCheckedAt().toEpochMilli() <= endTime)
                .map(snapshot -> new BalanceSnapshotOperationView(snapshot.getId(), snapshot.getSourceType(),
                        snapshot.getBalance(), snapshot.getCurrency(), snapshot.getStatus(), snapshot.getPrecisionType(),
                        snapshot.getErrorMessage(), snapshot.getCheckedAt()))
                .toList();
        return new OperationBalanceView(providerId, !items.isEmpty(), items);
    }

    @Transactional(readOnly = true)
    public TaskQueryResult operationsTasks(long providerId, TaskQueryCommand command) {
        requireProvider(providerId);
        int limit = command == null || command.limit() == null ? 20 : command.limit();
        if (limit < 1 || limit > 100) {
            throw new ValidationException("INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
        List<ModelProviderTaskEntity> tasks;
        if (command != null && StringUtils.hasText(command.taskId())) {
            tasks = taskRepository.findByProviderIdAndTaskId(providerId, command.taskId().trim()).map(List::of).orElse(List.of());
        } else {
            tasks = new ArrayList<>(taskRepository.findByProviderIdOrderByIdDesc(providerId));
            if (command != null && StringUtils.hasText(command.cursor())) {
                long cursor = parseCursor(command.cursor());
                tasks.removeIf(task -> task.getId() >= cursor);
            }
            if (tasks.size() > limit) {
                tasks = tasks.subList(0, limit);
            }
        }
        List<TaskOperationView> views = tasks.stream().map(ProviderOperationService::toTaskView).toList();
        String nextCursor = views.isEmpty() ? null : String.valueOf(views.get(views.size() - 1).id());
        return new TaskQueryResult(views, nextCursor, limit);
    }

    @Transactional
    public TaskOperationView snapshotTask(long providerId, SnapshotTaskCommand command) {
        requireProvider(providerId);
        String taskId = requireText(command.taskId(), "INVALID_TASK_ID", "taskId is required.");
        if (!StringUtils.hasText(command.status())) {
            throw new ValidationException("INVALID_TASK_STATUS", "status is required.");
        }
        if (StringUtils.hasText(command.payloadJson())) {
            validateJson(command.payloadJson(), "INVALID_TASK_PAYLOAD", "payloadJson must be valid JSON.");
        }
        Instant now = clock.instant();
        ModelProviderTaskEntity entity = taskRepository.findByProviderIdAndTaskId(providerId, taskId)
                .orElseGet(() -> {
                    ModelProviderTaskEntity created = new ModelProviderTaskEntity();
                    created.setProviderId(providerId);
                    created.setTaskId(taskId);
                    created.setCreatedAt(now);
                    return created;
                });
        entity.setModelCode(normalize(command.modelCode()));
        entity.setStatus(command.status().trim());
        entity.setPayloadJson(normalize(command.payloadJson()));
        entity.setUpdatedAt(now);
        return toTaskView(taskRepository.save(entity));
    }

    @Transactional(readOnly = true)
    public RelayCatalogView relayCatalog(long providerId) {
        ModelProviderEntity provider = requireProvider(providerId);
        ModelOfficialRelayCredentialEntity credential = relayCredentialRepository.findByProviderId(providerId).orElse(null);
        List<AiModelEntity> models = modelRepository.findByProviderIdOrderByIdAsc(providerId);
        Map<Long, ModelOfficialRelaySelectionEntity> selections = new LinkedHashMap<>();
        relaySelectionRepository.findByProviderIdOrderByModelIdAsc(providerId)
                .forEach(selection -> selections.put(selection.getModelId(), selection));
        List<RelayModelView> views = models.stream()
                .map(model -> toRelayModelView(model, selections.get(model.getId())))
                .toList();
        return new RelayCatalogView(providerId, provider.getBaseUrl(), credential != null && credential.isValid(),
                credential == null ? null : credential.getCredentialHint(),
                credential == null ? null : credential.getSyncedAt(), views);
    }

    @Transactional
    public RelayConnectionView updateRelayConnection(long providerId, RelayConnectionCommand command, String username) {
        ModelProviderEntity provider = requireProvider(providerId);
        if (!Objects.equals(provider.getBaseUrl(), command.expectedBaseUrl())) {
            throw new ConflictException("RELAY_CONNECTION_VERSION_CONFLICT", "expectedBaseUrl does not match the current baseUrl.");
        }
        String baseUrl = requireText(command.baseUrl(), "INVALID_BASE_URL", "baseUrl is required.");
        Instant now = clock.instant();
        provider.update(provider.getCode(), provider.getDisplayName(), provider.getProtocol(), baseUrl,
                provider.getApiKeyEnv(), provider.isEnabled(), now);
        providerRepository.save(provider);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("baseUrl", baseUrl);
        payload.put("updatedBy", username);
        payload.put("updatedAt", now.toString());
        saveSetting("official-relay.connection." + providerId, writeJson(payload));
        return new RelayConnectionView(baseUrl, username, now);
    }

    @Transactional
    public RelayCredentialView saveRelayCredential(long providerId, String apiKey, String username) {
        requireProvider(providerId);
        String key = requireText(apiKey, "INVALID_API_KEY", "apiKey is required.");
        Instant now = clock.instant();
        ModelOfficialRelayCredentialEntity credential = relayCredentialRepository.findByProviderId(providerId)
                .orElseGet(() -> {
                    ModelOfficialRelayCredentialEntity created = new ModelOfficialRelayCredentialEntity();
                    created.setProviderId(providerId);
                    created.setCreatedAt(now);
                    return created;
                });
        credential.setCredentialFingerprint(sha256(key));
        credential.setCredentialHint(hintOf(key));
        credential.setAuthorizedModelsJson(writeJson(modelRepository.findByProviderIdOrderByIdAsc(providerId).stream()
                .map(AiModelEntity::getModelCode).toList()));
        credential.setValid(true);
        credential.setSyncedAt(now);
        credential.setUpdatedBy(username);
        credential.setUpdatedAt(now);
        relayCredentialRepository.save(credential);
        return new RelayCredentialView(providerId, credential.getCredentialHint(), credential.getCredentialFingerprint(),
                credential.isValid(), credential.getSyncedAt(), credential.getUpdatedBy());
    }

    @Transactional
    public RelayCatalogView syncRelay(long providerId, String username) {
        ModelProviderEntity provider = requireProvider(providerId);
        ModelOfficialRelayCredentialEntity credential = relayCredentialRepository.findByProviderId(providerId)
                .orElseThrow(() -> new ConflictException("RELAY_CREDENTIAL_NOT_CONFIGURED", "Configure the relay credential before syncing."));
        Instant now = clock.instant();
        List<AiModelEntity> models = modelRepository.findByProviderIdOrderByIdAsc(providerId);
        for (AiModelEntity model : models) {
            if (relaySelectionRepository.findByProviderIdAndModelId(providerId, model.getId()).isEmpty()) {
                ModelOfficialRelaySelectionEntity selection = new ModelOfficialRelaySelectionEntity();
                selection.setProviderId(providerId);
                selection.setModelId(model.getId());
                selection.setSelected(false);
                selection.setDisplayed(true);
                selection.setVersion(0L);
                selection.setUpdatedBy(username);
                selection.setCreatedAt(now);
                selection.setUpdatedAt(now);
                relaySelectionRepository.save(selection);
            }
        }
        credential.setAuthorizedModelsJson(writeJson(models.stream().map(AiModelEntity::getModelCode).toList()));
        credential.setSyncedAt(now);
        credential.setUpdatedBy(username);
        credential.setUpdatedAt(now);
        relayCredentialRepository.save(credential);
        saveSetting("official-relay.last-sync." + providerId, now.toString());
        return relayCatalog(providerId);
    }

    @Transactional
    public RelayModelView changeRelaySelection(long providerId, RelaySelectionCommand command, String username) {
        requireProvider(providerId);
        if (command.modelId() == null) {
            throw new ValidationException("INVALID_MODEL_ID", "modelId is required.");
        }
        AiModelEntity model = modelRepository.findById(command.modelId())
                .filter(candidate -> candidate.getProviderId() == providerId)
                .orElseThrow(() -> new NotFoundException("MODEL_NOT_FOUND", "Model was not found for this provider."));
        ModelOfficialRelaySelectionEntity selection = relaySelectionRepository
                .findByProviderIdAndModelId(providerId, model.getId()).orElse(null);
        long currentVersion = selection == null ? 0L : selection.getVersion();
        long expectedVersion = command.expectedVersion() == null ? 0L : command.expectedVersion();
        if (currentVersion != expectedVersion) {
            throw new ConflictException("RELAY_SELECTION_VERSION_CONFLICT", "The relay selection was modified by another request.");
        }
        Instant now = clock.instant();
        if (selection == null) {
            selection = new ModelOfficialRelaySelectionEntity();
            selection.setProviderId(providerId);
            selection.setModelId(model.getId());
            selection.setDisplayed(true);
            selection.setCreatedAt(now);
        }
        selection.setSelected(Boolean.TRUE.equals(command.selected()));
        selection.setVersion(currentVersion + 1);
        selection.setUpdatedBy(username);
        selection.setUpdatedAt(now);
        relaySelectionRepository.save(selection);
        if (Boolean.TRUE.equals(command.activate())) {
            if (!Boolean.TRUE.equals(command.selected())) {
                throw new ValidationException("INVALID_RELAY_SELECTION", "Only a selected model can be activated.");
            }
            model.changeEnabled(true, now);
            modelRepository.save(model);
        }
        return toRelayModelView(model, selection);
    }

    @Transactional
    public List<RelayModelView> changeRelayDisplay(long providerId, List<RelayDisplayChange> changes, String username) {
        requireProvider(providerId);
        if (changes == null || changes.isEmpty()) {
            throw new ValidationException("INVALID_RELAY_DISPLAY", "changes must not be empty.");
        }
        Instant now = clock.instant();
        List<ModelOfficialRelaySelectionEntity> updated = new ArrayList<>();
        for (RelayDisplayChange change : changes) {
            if (change.modelId() == null) {
                throw new ValidationException("INVALID_MODEL_ID", "modelId is required.");
            }
            ModelOfficialRelaySelectionEntity selection = relaySelectionRepository
                    .findByProviderIdAndModelId(providerId, change.modelId()).orElse(null);
            long currentVersion = selection == null ? 0L : selection.getVersion();
            if (currentVersion != (change.expectedVersion() == null ? 0L : change.expectedVersion())) {
                throw new ConflictException("RELAY_SELECTION_VERSION_CONFLICT", "The relay selection was modified by another request.");
            }
            if (selection == null) {
                selection = new ModelOfficialRelaySelectionEntity();
                selection.setProviderId(providerId);
                selection.setModelId(change.modelId());
                selection.setSelected(false);
                selection.setCreatedAt(now);
            }
            selection.setDisplayed(Boolean.TRUE.equals(change.displayed()));
            selection.setVersion(currentVersion + 1);
            selection.setUpdatedBy(username);
            selection.setUpdatedAt(now);
            updated.add(relaySelectionRepository.save(selection));
        }
        List<RelayModelView> views = new ArrayList<>();
        for (ModelOfficialRelaySelectionEntity selection : updated) {
            modelRepository.findById(selection.getModelId())
                    .ifPresent(model -> views.add(toRelayModelView(model, selection)));
        }
        return views;
    }

    @Transactional(readOnly = true)
    public RelayUsageView relayUsage(long providerId) {
        ModelProviderEntity provider = requireProvider(providerId);
        List<ModelRequestLogEntity> logs = requestLogRepository.findByProviderCode(provider.getCode());
        Map<String, long[]> aggregates = new LinkedHashMap<>();
        for (ModelRequestLogEntity log : logs) {
            long[] values = aggregates.computeIfAbsent(log.getModelCode(), key -> new long[2]);
            values[0]++;
            values[1] += log.getElapsedMs();
        }
        List<RelayUsageItemView> items = aggregates.entrySet().stream()
                .map(entry -> new RelayUsageItemView(entry.getKey(), entry.getValue()[0], entry.getValue()[1]))
                .toList();
        long totalRequests = items.stream().mapToLong(RelayUsageItemView::requests).sum();
        long totalElapsed = items.stream().mapToLong(RelayUsageItemView::elapsedMs).sum();
        return new RelayUsageView(providerId, totalRequests, totalElapsed, items);
    }

    @Transactional(readOnly = true)
    public NewApiAccountView newApiAccount(long providerId) {
        requireProvider(providerId);
        ModelNewApiAccountEntity account = newApiAccountRepository.findByProviderId(providerId).orElse(null);
        if (account == null) {
            return new NewApiAccountView(providerId, false, null, null, null, null, null, null);
        }
        return new NewApiAccountView(providerId, true, account.getUpstreamUserId(), account.getAccessTokenHint(),
                account.getGroupName(), account.getTokenId(), account.getUpdatedBy(), account.getUpdatedAt());
    }

    @Transactional(readOnly = true)
    public PageResult<NewApiTokenView> newApiTokens(long providerId, int page, int size) {
        requireProvider(providerId);
        PageRequest pageRequest = ModelPaging.of(page, size);
        Page<ModelNewApiTokenEntity> result = newApiTokenRepository
                .findByProviderIdOrderByUpstreamTokenIdAsc(providerId, pageRequest);
        return new PageResult<>(result.stream().map(ProviderOperationService::toNewApiTokenView).toList(),
                page, size, result.getTotalElements());
    }

    @Transactional
    public NewApiAccountView bindNewApiToken(long providerId, long tokenId, String groupName) {
        requireProvider(providerId);
        if (tokenId <= 0) {
            throw new ValidationException("INVALID_TOKEN_ID", "tokenId must be positive.");
        }
        newApiTokenRepository.findByProviderIdAndUpstreamTokenId(providerId, tokenId)
                .orElseThrow(() -> new NotFoundException("NEWAPI_TOKEN_NOT_FOUND", "NewAPI token was not found."));
        String group = requireText(groupName, "INVALID_GROUP_NAME", "group is required.");
        ModelNewApiAccountEntity account = newApiAccountRepository.findByProviderId(providerId)
                .orElseGet(() -> {
                    ModelNewApiAccountEntity created = new ModelNewApiAccountEntity();
                    created.setProviderId(providerId);
                    created.setCreatedAt(clock.instant());
                    return created;
                });
        Instant now = clock.instant();
        account.setTokenId(tokenId);
        account.setGroupName(group);
        if (account.getUpdatedBy() == null) account.setUpdatedBy(currentUsername());
        account.setUpdatedAt(now);
        newApiAccountRepository.save(account);
        return newApiAccount(providerId);
    }

    @Transactional(readOnly = true)
    public PageResult<NewApiCatalogView> newApiCatalog(long providerId, String groupName, int page, int size) {
        requireProvider(providerId);
        PageRequest pageRequest = ModelPaging.of(page, size);
        Page<ModelNewApiCatalogEntity> result = newApiCatalogRepository
                .findByProviderIdAndGroupNameOrderByExternalModelAsc(providerId, groupName.trim(), pageRequest);
        return new PageResult<>(result.stream().map(ProviderOperationService::toNewApiCatalogView).toList(),
                page, size, result.getTotalElements());
    }

    @Transactional
    public NewApiTokenView createNewApiToken(long providerId, String groupName) {
        requireProvider(providerId);
        String group = requireText(groupName, "INVALID_GROUP_NAME", "group is required.");
        long nextId = newApiTokenRepository.findTopByProviderIdOrderByUpstreamTokenIdDesc(providerId)
                .map(token -> token.getUpstreamTokenId() + 1).orElse(1L);
        Instant now = clock.instant();
        ModelNewApiTokenEntity token = new ModelNewApiTokenEntity();
        token.setProviderId(providerId);
        token.setUpstreamTokenId(nextId);
        token.setName("local-token-" + nextId);
        token.setGroupName(group);
        token.setStatus("ENABLED");
        token.setRemainQuota(0L);
        token.setUsedQuota(0L);
        token.setCreatedAt(now);
        token.setUpdatedAt(now);
        newApiTokenRepository.save(token);
        ModelNewApiAccountEntity account = newApiAccountRepository.findByProviderId(providerId)
                .orElseGet(() -> {
                    ModelNewApiAccountEntity created = new ModelNewApiAccountEntity();
                    created.setProviderId(providerId);
                    created.setCreatedAt(now);
                    return created;
                });
        account.setTokenId(nextId);
        account.setGroupName(group);
        account.setUpdatedBy(currentUsername());
        account.setUpdatedAt(now);
        newApiAccountRepository.save(account);
        return toNewApiTokenView(token);
    }

    @Transactional
    public NewApiImportView importNewApiModels(
            long providerId, String groupName, List<NewApiImportSelection> selections, String username) {
        requireProvider(providerId);
        String group = requireText(groupName, "INVALID_GROUP_NAME", "group is required.");
        List<ModelNewApiCatalogEntity> catalog = newApiCatalogRepository
                .findByProviderIdAndGroupNameOrderByExternalModelAsc(providerId, group);
        if (catalog.isEmpty()) {
            throw new ValidationException("NEWAPI_CATALOG_EMPTY", "No NewAPI catalog snapshot exists for this group.");
        }
        List<ModelNewApiCatalogEntity> chosen = new ArrayList<>();
        if (selections == null || selections.isEmpty()) {
            chosen.addAll(catalog);
        } else {
            for (NewApiImportSelection selection : selections) {
                String external = requireText(selection.externalModel(), "INVALID_EXTERNAL_MODEL", "externalModel is required.");
                ModelNewApiCatalogEntity entry = catalog.stream()
                        .filter(candidate -> candidate.getExternalModel().equals(external)).findFirst()
                        .orElseThrow(() -> new NotFoundException("NEWAPI_CATALOG_MODEL_NOT_FOUND", "Catalog model was not found."));
                chosen.add(entry);
            }
        }
        Instant now = clock.instant();
        List<ImportedModelView> created = new ArrayList<>();
        int skipped = 0;
        for (ModelNewApiCatalogEntity entry : chosen) {
            if (modelRepository.existsByModelCode(entry.getExternalModel())) {
                skipped++;
                continue;
            }
            AiModelEntity model = new AiModelEntity(providerId, entry.getExternalModel(),
                    StringUtils.hasText(entry.getDisplayName()) ? entry.getDisplayName() : entry.getExternalModel(),
                    entry.getCapability(), BigDecimal.ZERO.setScale(4), false, now);
            modelRepository.save(model);
            created.add(new ImportedModelView(model.getId(), model.getModelCode(), model.getDisplayName(),
                    model.getCapability(), model.isEnabled()));
        }
        return new NewApiImportView(providerId, created.size(), skipped, created);
    }

    @Transactional
    public NewApiTokenView snapshotNewApiToken(long providerId, NewApiTokenSnapshot command) {
        requireProvider(providerId);
        Instant now = clock.instant();
        ModelNewApiTokenEntity token = newApiTokenRepository
                .findByProviderIdAndUpstreamTokenId(providerId, command.upstreamTokenId())
                .orElseGet(() -> {
                    ModelNewApiTokenEntity created = new ModelNewApiTokenEntity();
                    created.setProviderId(providerId);
                    created.setUpstreamTokenId(command.upstreamTokenId());
                    created.setCreatedAt(now);
                    return created;
                });
        token.setName(normalize(command.name()));
        token.setGroupName(requireText(command.groupName(), "INVALID_GROUP_NAME", "groupName is required."));
        token.setStatus(requireText(command.status(), "INVALID_TOKEN_STATUS", "status is required."));
        token.setRemainQuota(command.remainQuota() == null ? 0L : command.remainQuota());
        token.setUsedQuota(command.usedQuota() == null ? 0L : command.usedQuota());
        token.setUpdatedAt(now);
        return toNewApiTokenView(newApiTokenRepository.save(token));
    }

    @Transactional
    public NewApiCatalogView snapshotNewApiCatalog(long providerId, NewApiCatalogSnapshot command) {
        requireProvider(providerId);
        String group = requireText(command.groupName(), "INVALID_GROUP_NAME", "groupName is required.");
        String external = requireText(command.externalModel(), "INVALID_EXTERNAL_MODEL", "externalModel is required.");
        Instant now = clock.instant();
        ModelNewApiCatalogEntity entry = newApiCatalogRepository
                .findByProviderIdAndGroupNameAndExternalModel(providerId, group, external)
                .orElseGet(() -> {
                    ModelNewApiCatalogEntity created = new ModelNewApiCatalogEntity();
                    created.setProviderId(providerId);
                    created.setGroupName(group);
                    created.setExternalModel(external);
                    created.setCreatedAt(now);
                    return created;
                });
        entry.setDisplayName(normalize(command.displayName()));
        entry.setCapability(StringUtils.hasText(command.capability()) ? command.capability().trim().toUpperCase() : "TEXT");
        entry.setPricingJson(normalize(command.pricingJson()));
        entry.setUpdatedAt(now);
        return toNewApiCatalogView(newApiCatalogRepository.save(entry));
    }

    private ModelProviderEntity requireProvider(long providerId) {
        return providerRepository.findById(providerId)
                .orElseThrow(() -> new NotFoundException("MODEL_PROVIDER_NOT_FOUND", "Model provider was not found."));
    }

    private String currentUsername() {
        return identityService.currentPrincipal().username();
    }

    private void saveSetting(String key, String value) {
        ModelSettingEntity setting = settingRepository.findBySettingKey(key).orElseGet(() -> {
            ModelSettingEntity created = new ModelSettingEntity();
            created.setSettingKey(key);
            return created;
        });
        setting.setSettingValue(value);
        setting.setUpdatedAt(clock.instant());
        settingRepository.save(setting);
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new ValidationException("INVALID_JSON", "Value cannot be serialized as JSON.");
        }
    }

    private void validateJson(String json, String code, String message) {
        try {
            objectMapper.readTree(json);
        } catch (JacksonException exception) {
            throw new ValidationException(code, message);
        }
    }

    private static long parseCursor(String cursor) {
        try {
            return Long.parseLong(cursor.trim());
        } catch (NumberFormatException exception) {
            throw new ValidationException("INVALID_CURSOR", "cursor must be a number.");
        }
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }

    private static String hintOf(String value) {
        String tail = value.length() <= 4 ? value : value.substring(value.length() - 4);
        return "****" + tail;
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

    private static TaskOperationView toTaskView(ModelProviderTaskEntity entity) {
        return new TaskOperationView(entity.getId(), entity.getProviderId(), entity.getTaskId(), entity.getModelCode(),
                entity.getStatus(), entity.getPayloadJson(), entity.getCreatedAt(), entity.getUpdatedAt());
    }

    private static RelayModelView toRelayModelView(
            AiModelEntity model, ModelOfficialRelaySelectionEntity selection) {
        boolean selected = selection != null && selection.isSelected();
        boolean displayed = selection == null || selection.isDisplayed();
        long version = selection == null ? 0L : selection.getVersion();
        return new RelayModelView(model.getId(), model.getModelCode(), model.getDisplayName(), model.getCapability(),
                model.isEnabled(), selected, displayed, version);
    }

    private static NewApiTokenView toNewApiTokenView(ModelNewApiTokenEntity entity) {
        return new NewApiTokenView(entity.getId(), entity.getProviderId(), entity.getUpstreamTokenId(),
                entity.getName(), entity.getGroupName(), entity.getStatus(), entity.getRemainQuota(),
                entity.getUsedQuota(), entity.getCreatedAt(), entity.getUpdatedAt());
    }

    private static NewApiCatalogView toNewApiCatalogView(ModelNewApiCatalogEntity entity) {
        return new NewApiCatalogView(entity.getId(), entity.getProviderId(), entity.getGroupName(),
                entity.getExternalModel(), entity.getDisplayName(), entity.getCapability(),
                entity.getPricingJson(), entity.getCreatedAt(), entity.getUpdatedAt());
    }

    public record ProviderSummaryView(long providerId, String code, String displayName, String protocol,
                                      boolean enabled, int modelCount, int enabledModelCount, long channelCount) {
    }

    public record ProviderManagementSummaryView(int totalProviders, int enabledProviders, int totalModels,
                                                int enabledModels, long totalChannels,
                                                List<ProviderSummaryView> providers) {
    }

    public record ProviderStatusView(long id, boolean enabled, Instant updatedAt) {
    }

    public record OperationsCapabilitiesView(long providerId, String providerCode, String protocol,
                                             List<String> modes, boolean balanceSupported,
                                             boolean taskQuerySupported, boolean localSnapshotOnly,
                                             String message) {
    }

    public record BalanceSnapshotOperationView(long id, String sourceType, BigDecimal balance, String currency,
                                               String status, String precisionType, String errorMessage,
                                               Instant checkedAt) {
    }

    public record OperationBalanceView(long providerId, boolean available,
                                       List<BalanceSnapshotOperationView> snapshots) {
    }

    public record TaskOperationView(long id, long providerId, String taskId, String modelCode, String status,
                                    String payloadJson, Instant createdAt, Instant updatedAt) {
    }

    public record TaskQueryResult(List<TaskOperationView> items, String nextCursor, int limit) {
    }

    public record TaskQueryCommand(String taskId, String cursor, Integer limit) {
    }

    public record SnapshotTaskCommand(String taskId, String modelCode, String status, String payloadJson) {
    }

    public record RelayModelView(long modelId, String modelCode, String displayName, String capability,
                                 boolean enabled, boolean selected, boolean displayed, long version) {
    }

    public record RelayCatalogView(long providerId, String baseUrl, boolean credentialConfigured,
                                   String credentialHint, Instant syncedAt, List<RelayModelView> models) {
    }

    public record RelayConnectionView(String baseUrl, String updatedBy, Instant updatedAt) {
    }

    public record RelayCredentialView(long providerId, String credentialHint, String credentialFingerprint,
                                      boolean valid, Instant syncedAt, String updatedBy) {
    }

    public record RelayUsageItemView(String modelCode, long requests, long elapsedMs) {
    }

    public record RelayUsageView(long providerId, long totalRequests, long totalElapsedMs,
                                 List<RelayUsageItemView> items) {
    }

    public record NewApiAccountView(long providerId, boolean configured, Long upstreamUserId,
                                    String accessTokenHint, String groupName, Long tokenId,
                                    String updatedBy, Instant updatedAt) {
    }

    public record NewApiTokenView(long id, long providerId, long upstreamTokenId, String name, String groupName,
                                  String status, long remainQuota, long usedQuota, Instant createdAt,
                                  Instant updatedAt) {
    }

    public record NewApiCatalogView(long id, long providerId, String groupName, String externalModel,
                                    String displayName, String capability, String pricingJson,
                                    Instant createdAt, Instant updatedAt) {
    }

    public record ImportedModelView(long id, String modelCode, String displayName, String capability, boolean enabled) {
    }

    public record NewApiImportView(long providerId, int createdCount, int skippedCount,
                                  List<ImportedModelView> created) {
    }

    public record RelayConnectionCommand(String expectedBaseUrl, String baseUrl) {
    }

    public record RelaySelectionCommand(Long modelId, Long expectedVersion, Boolean selected, boolean activate) {
    }

    public record RelayDisplayChange(Long modelId, Long expectedVersion, Boolean displayed) {
    }

    public record NewApiImportSelection(String externalModel) {
    }

    public record NewApiTokenSnapshot(long upstreamTokenId, String name, String groupName, String status,
                                      Long remainQuota, Long usedQuota) {
    }

    public record NewApiCatalogSnapshot(String groupName, String externalModel, String displayName,
                                        String capability, String pricingJson) {
    }
}
