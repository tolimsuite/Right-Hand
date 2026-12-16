package com.righthand.model.service;

import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.identity.service.IdentityService;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelBalanceSnapshotEntity;
import com.righthand.model.infrastructure.persistence.ModelBalanceSnapshotRepository;
import com.righthand.model.infrastructure.persistence.ModelCapabilityEntity;
import com.righthand.model.infrastructure.persistence.ModelCapabilityRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import com.righthand.model.infrastructure.persistence.ModelSettingEntity;
import com.righthand.model.infrastructure.persistence.ModelSettingRepository;
import com.righthand.model.infrastructure.persistence.ModelTokendanceAuthorizationEntity;
import com.righthand.model.infrastructure.persistence.ModelTokendanceAuthorizationRepository;
import com.righthand.model.infrastructure.persistence.ModelTokendanceCatalogEntity;
import com.righthand.model.infrastructure.persistence.ModelTokendanceCatalogRepository;
import com.righthand.model.infrastructure.persistence.ModelTokendanceCredentialEntity;
import com.righthand.model.infrastructure.persistence.ModelTokendanceCredentialRepository;
import com.righthand.model.infrastructure.persistence.ModelTokendancePaymentEntity;
import com.righthand.model.infrastructure.persistence.ModelTokendancePaymentRepository;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class TokenDanceService {
    private static final String CATALOG_STATE_KEY = "tokendance.catalog.state";

    private final ModelProviderRepository providerRepository;
    private final AiModelRepository modelRepository;
    private final ModelCapabilityRepository capabilityRepository;
    private final ModelBalanceSnapshotRepository snapshotRepository;
    private final ModelTokendanceAuthorizationRepository authorizationRepository;
    private final ModelTokendanceCredentialRepository credentialRepository;
    private final ModelTokendancePaymentRepository paymentRepository;
    private final ModelTokendanceCatalogRepository catalogRepository;
    private final ModelSettingRepository settingRepository;
    private final IdentityService identityService;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public TokenDanceService(
            ModelProviderRepository providerRepository,
            AiModelRepository modelRepository,
            ModelCapabilityRepository capabilityRepository,
            ModelBalanceSnapshotRepository snapshotRepository,
            ModelTokendanceAuthorizationRepository authorizationRepository,
            ModelTokendanceCredentialRepository credentialRepository,
            ModelTokendancePaymentRepository paymentRepository,
            ModelTokendanceCatalogRepository catalogRepository,
            ModelSettingRepository settingRepository,
            IdentityService identityService,
            ObjectMapper objectMapper,
            Clock clock) {
        this.providerRepository = providerRepository;
        this.modelRepository = modelRepository;
        this.capabilityRepository = capabilityRepository;
        this.snapshotRepository = snapshotRepository;
        this.authorizationRepository = authorizationRepository;
        this.credentialRepository = credentialRepository;
        this.paymentRepository = paymentRepository;
        this.catalogRepository = catalogRepository;
        this.settingRepository = settingRepository;
        this.identityService = identityService;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional
    public AuthorizationView startAuthorization(long providerId, AuthorizationStartCommand command) {
        requireProvider(providerId);
        LocalPrincipal principal = identityService.currentPrincipal();
        Instant now = clock.instant();
        String ref = UUID.randomUUID().toString().replace("-", "");
        ModelTokendanceAuthorizationEntity authorization = new ModelTokendanceAuthorizationEntity();
        authorization.setAuthorizationRef(ref);
        authorization.setProviderId(providerId);
        authorization.setAdminUserId(principal.id());
        authorization.setStatus("PENDING");
        authorization.setExpiresAt(now.plus(Duration.ofMinutes(10)));
        authorization.setCreatedAt(now);
        authorization.setUpdatedAt(now);
        authorizationRepository.save(authorization);
        return toAuthorizationView(authorization, "local://tokendance/oauth/authorize?ref=" + ref);
    }

    @Transactional
    public CredentialStatusView completeAuthorization(long providerId, CompleteAuthorizationCommand command) {
        requireProvider(providerId);
        String ref = requireText(command.authorizationRef(), "INVALID_AUTHORIZATION_REF", "authorizationRef is required.");
        String code = requireText(command.authorizationCode(), "INVALID_AUTHORIZATION_CODE", "authorizationCode is required.");
        ModelTokendanceAuthorizationEntity authorization = authorizationRepository.findByAuthorizationRef(ref)
                .filter(candidate -> candidate.getProviderId() == providerId)
                .orElseThrow(() -> new NotFoundException("TOKENDANCE_AUTHORIZATION_NOT_FOUND", "TokenDance authorization was not found."));
        if (!"PENDING".equals(authorization.getStatus())) {
            throw new ConflictException("TOKENDANCE_AUTHORIZATION_NOT_PENDING", "TokenDance authorization is not pending.");
        }
        Instant now = clock.instant();
        if (authorization.getExpiresAt().isBefore(now)) {
            authorization.setStatus("EXPIRED");
            authorization.setUpdatedAt(now);
            authorizationRepository.save(authorization);
            throw new ConflictException("TOKENDANCE_AUTHORIZATION_EXPIRED", "TokenDance authorization has expired.");
        }
        credentialRepository.findFirstByProviderIdAndStatusOrderByCredentialVersionDesc(providerId, "ACTIVE")
                .ifPresent(previous -> {
                    previous.setStatus("RETIRED");
                    previous.setRetiredAt(now);
                    previous.setUpdatedAt(now);
                    credentialRepository.save(previous);
                });
        int version = credentialRepository.findTopByProviderIdOrderByCredentialVersionDesc(providerId)
                .map(credential -> credential.getCredentialVersion() + 1).orElse(1);
        LocalPrincipal principal = identityService.currentPrincipal();
        ModelTokendanceCredentialEntity credential = new ModelTokendanceCredentialEntity();
        credential.setProviderId(providerId);
        credential.setCredentialVersion(version);
        credential.setAdminUserId(principal.id());
        credential.setCredentialValue(code);
        credential.setCredentialFingerprint(sha256(code));
        credential.setCredentialHint(hintOf(code));
        credential.setSourceType("OAUTH");
        credential.setStatus("ACTIVE");
        credential.setAuthorizedAt(now);
        credential.setCreatedAt(now);
        credential.setUpdatedAt(now);
        credentialRepository.save(credential);
        authorization.setStatus("SUCCEEDED");
        authorization.setCredentialVersion(version);
        authorization.setExchangedAt(now);
        authorization.setUpdatedAt(now);
        authorizationRepository.save(authorization);
        return toCredentialStatus(providerId, credential);
    }

    @Transactional(readOnly = true)
    public AuthorizationView authorizationStatus(long providerId, String authorizationRef) {
        requireProvider(providerId);
        ModelTokendanceAuthorizationEntity authorization = authorizationRepository.findByAuthorizationRef(authorizationRef)
                .filter(candidate -> candidate.getProviderId() == providerId)
                .orElseThrow(() -> new NotFoundException("TOKENDANCE_AUTHORIZATION_NOT_FOUND", "TokenDance authorization was not found."));
        return toAuthorizationView(authorization, null);
    }

    @Transactional(readOnly = true)
    public CredentialStatusView credentialStatus(long providerId) {
        requireProvider(providerId);
        ModelTokendanceCredentialEntity credential = credentialRepository
                .findFirstByProviderIdAndStatusOrderByCredentialVersionDesc(providerId, "ACTIVE")
                .or(() -> credentialRepository.findTopByProviderIdOrderByCredentialVersionDesc(providerId))
                .orElse(null);
        if (credential == null) {
            return new CredentialStatusView(providerId, false, null, null, null, null, null, null, null);
        }
        return toCredentialStatus(providerId, credential);
    }

    @Transactional
    public CredentialStatusView revokeCredential(long providerId) {
        requireProvider(providerId);
        ModelTokendanceCredentialEntity credential = credentialRepository
                .findFirstByProviderIdAndStatusOrderByCredentialVersionDesc(providerId, "ACTIVE")
                .orElseThrow(() -> new NotFoundException("TOKENDANCE_CREDENTIAL_NOT_FOUND", "No active TokenDance credential exists."));
        Instant now = clock.instant();
        credential.setStatus("REVOKED");
        credential.setRevokedAt(now);
        credential.setUpdatedAt(now);
        credentialRepository.save(credential);
        return toCredentialStatus(providerId, credential);
    }

    @Transactional(readOnly = true)
    public TokenDanceBalanceView balance(long providerId, boolean force) {
        requireProvider(providerId);
        ModelBalanceSnapshotEntity snapshot = snapshotRepository
                .findFirstByProviderIdOrderByCheckedAtDescIdDesc(providerId).orElse(null);
        if (snapshot == null) {
            return new TokenDanceBalanceView(providerId, false, null, null, null, "NO_SNAPSHOT", null,
                    "No persisted balance snapshot exists. No upstream HTTP call is made.");
        }
        return new TokenDanceBalanceView(providerId, true, snapshot.getBalance(), snapshot.getCurrency(),
                snapshot.getSourceType(), snapshot.getStatus(), snapshot.getCheckedAt(), null);
    }

    @Transactional
    public PaymentView createPayment(long providerId, PaymentCreateCommand command) {
        requireProvider(providerId);
        LocalPrincipal principal = identityService.currentPrincipal();
        int amount = command.amount() == null ? 0 : command.amount();
        if (amount <= 0) {
            throw new ValidationException("INVALID_PAYMENT_AMOUNT", "amount must be positive.");
        }
        String requestHash = requireText(command.requestHash(), "INVALID_REQUEST_HASH", "requestHash is required.");
        if (requestHash.length() > 64) {
            throw new ValidationException("INVALID_REQUEST_HASH", "requestHash must be at most 64 characters.");
        }
        ModelTokendancePaymentEntity existing = paymentRepository
                .findByProviderIdAndAdminUserIdAndRequestHash(providerId, principal.id(), requestHash).orElse(null);
        if (existing != null) {
            return toPaymentView(existing);
        }
        Integer credentialVersion = credentialRepository
                .findFirstByProviderIdAndStatusOrderByCredentialVersionDesc(providerId, "ACTIVE")
                .map(ModelTokendanceCredentialEntity::getCredentialVersion).orElse(null);
        Instant now = clock.instant();
        ModelTokendancePaymentEntity payment = new ModelTokendancePaymentEntity();
        payment.setProviderId(providerId);
        payment.setCredentialVersion(credentialVersion);
        payment.setAdminUserId(principal.id());
        payment.setRequestHash(requestHash);
        payment.setAmount(amount);
        payment.setStatus("AWAITING_CONFIRMATION");
        payment.setUserConfirmedAt(now);
        payment.setCreatedAt(now);
        payment.setUpdatedAt(now);
        return toPaymentView(paymentRepository.save(payment));
    }

    @Transactional(readOnly = true)
    public PaymentView paymentStatus(long providerId, long paymentId) {
        requireProvider(providerId);
        ModelTokendancePaymentEntity payment = paymentRepository.findByIdAndProviderId(paymentId, providerId)
                .orElseThrow(() -> new NotFoundException("TOKENDANCE_PAYMENT_NOT_FOUND", "TokenDance payment was not found."));
        return toPaymentView(payment);
    }

    @Transactional(readOnly = true)
    public PageResult<TokenDanceCatalogView> listCatalog(String keyword, Long providerId, int page, int size) {
        ModelPaging.of(page, size);
        String normalized = StringUtils.hasText(keyword) ? keyword.trim().toLowerCase() : null;
        List<ModelTokendanceCatalogEntity> all = catalogRepository.findAllByOrderByExternalModelIdAsc();
        List<ModelTokendanceCatalogEntity> filtered = all.stream()
                .filter(entry -> normalized == null
                        || entry.getExternalModelId().toLowerCase().contains(normalized)
                        || entry.getDisplayName().toLowerCase().contains(normalized))
                .toList();
        int from = Math.min(page * size, filtered.size());
        int to = Math.min(from + size, filtered.size());
        return new PageResult<>(filtered.subList(from, to).stream().map(TokenDanceService::toCatalogView).toList(),
                page, size, filtered.size());
    }

    @Transactional(readOnly = true)
    public CatalogStatusView catalogStatus() {
        return loadCatalogState();
    }

    @Transactional
    public CatalogStatusView refreshCatalog() {
        Instant now = clock.instant();
        int count = (int) catalogRepository.count();
        CatalogState state = new CatalogState(count > 0 ? "READY" : "EMPTY",
                "local-" + now.toEpochMilli(), now.toString(), count);
        saveSetting(CATALOG_STATE_KEY, writeJson(state));
        return new CatalogStatusView(state.status(), state.catalogVersion(), now, state.itemCount());
    }

    @Transactional(readOnly = true)
    public TokenDanceCatalogView catalogDetail(String externalModelId) {
        return toCatalogView(requireCatalogEntry(externalModelId));
    }

    @Transactional(readOnly = true)
    public CatalogPreviewView catalogPreview(String externalModelId, long providerId, String protocol) {
        requireProvider(providerId);
        ModelTokendanceCatalogEntity entry = requireCatalogEntry(externalModelId);
        AiModelEntity existing = modelRepository.findByModelCodeAndProviderId(entry.getExternalModelId(), providerId).orElse(null);
        boolean canImport = existing == null;
        String note = canImport
                ? "Import creates a disabled model draft."
                : "A model with this code already exists for the provider.";
        return new CatalogPreviewView(toCatalogView(entry), existing == null ? null : existing.getId(),
                existing == null ? null : existing.getModelCode(), canImport, note, protocol);
    }

    @Transactional
    public CatalogImportView importCatalog(CatalogImportCommand command) {
        if (command.providerId() == null) {
            throw new ValidationException("INVALID_PROVIDER_ID", "providerId is required.");
        }
        requireProvider(command.providerId());
        if (StringUtils.hasText(command.catalogVersion())
                && !command.catalogVersion().trim().equals(loadCatalogState().catalogVersion())) {
            throw new ConflictException("TOKENDANCE_CATALOG_VERSION_CONFLICT", "The catalog version is no longer current.");
        }
        List<ModelTokendanceCatalogEntity> chosen = new ArrayList<>();
        if (command.selections() == null || command.selections().isEmpty()) {
            chosen.addAll(catalogRepository.findAllByOrderByExternalModelIdAsc());
        } else {
            for (CatalogImportSelection selection : command.selections()) {
                chosen.add(requireCatalogEntry(selection.externalModelId()));
            }
        }
        if (chosen.isEmpty()) {
            throw new ValidationException("TOKENDANCE_CATALOG_EMPTY", "The TokenDance catalog snapshot is empty.");
        }
        Instant now = clock.instant();
        List<ImportedModelView> created = new ArrayList<>();
        int skipped = 0;
        for (ModelTokendanceCatalogEntity entry : chosen) {
            if (modelRepository.existsByModelCode(entry.getExternalModelId())) {
                skipped++;
                continue;
            }
            AiModelEntity model = new AiModelEntity(command.providerId(), entry.getExternalModelId(),
                    entry.getDisplayName(), entry.getCapability(), extractUnitCost(entry.getPricingJson()),
                    false, now);
            modelRepository.save(model);
            created.add(new ImportedModelView(model.getId(), model.getModelCode(), model.getDisplayName(),
                    model.getCapability(), model.isEnabled()));
        }
        return new CatalogImportView(command.providerId(), created.size(), skipped, created);
    }

    @Transactional
    public RepairPricingView repairEmptyPricing(String externalModelId, RepairPricingCommand command) {
        if (command.providerId() == null) {
            throw new ValidationException("INVALID_PROVIDER_ID", "providerId is required.");
        }
        requireProvider(command.providerId());
        ModelTokendanceCatalogEntity entry = requireCatalogEntry(externalModelId);
        AiModelEntity model = modelRepository.findByModelCodeAndProviderId(externalModelId, command.providerId())
                .orElseThrow(() -> new NotFoundException("MODEL_NOT_FOUND", "Model was not found for this provider."));
        if (command.configVersion() != null && model.getUpdatedAt().toEpochMilli() != command.configVersion()) {
            throw new ConflictException("MODEL_CONFIG_VERSION_CONFLICT", "The model configuration has changed.");
        }
        if (model.getUnitCost().signum() == 0 && StringUtils.hasText(entry.getPricingJson())) {
            model.update(model.getProviderId(), model.getModelCode(), model.getDisplayName(), model.getCapability(),
                    extractUnitCost(entry.getPricingJson()), model.isEnabled(), clock.instant());
            modelRepository.save(model);
        }
        if (capabilityRepository.findByModelIdAndCapabilityCode(model.getId(), entry.getCapability()) == null) {
            ModelCapabilityEntity capability = new ModelCapabilityEntity();
            capability.setModelId(model.getId());
            capability.setCapabilityCode(entry.getCapability());
            capability.setGenerateMode(entry.getCapability());
            capability.setDefinitionJson(entry.getPricingJson());
            capability.setSortOrder(0);
            Instant now = clock.instant();
            capability.setCreatedAt(now);
            capability.setUpdatedAt(now);
            capabilityRepository.save(capability);
        }
        return new RepairPricingView(model.getId(), model.getModelCode(), model.getUnitCost(), model.getUpdatedAt());
    }

    @Transactional
    public List<TokenDanceCatalogView> snapshotCatalog(List<CatalogSnapshotEntry> entries) {
        if (entries == null || entries.isEmpty()) {
            throw new ValidationException("INVALID_CATALOG_SNAPSHOT", "entries must not be empty.");
        }
        Instant now = clock.instant();
        List<TokenDanceCatalogView> views = new ArrayList<>();
        for (CatalogSnapshotEntry entry : entries) {
            String externalModelId = requireText(entry.externalModelId(), "INVALID_EXTERNAL_MODEL", "externalModelId is required.");
            ModelTokendanceCatalogEntity entity = catalogRepository.findByExternalModelId(externalModelId)
                    .orElseGet(() -> {
                        ModelTokendanceCatalogEntity created = new ModelTokendanceCatalogEntity();
                        created.setExternalModelId(externalModelId);
                        created.setCreatedAt(now);
                        return created;
                    });
            entity.setDisplayName(StringUtils.hasText(entry.displayName()) ? entry.displayName().trim() : externalModelId);
            entity.setCapability(StringUtils.hasText(entry.capability()) ? entry.capability().trim().toUpperCase() : "TEXT");
            entity.setPricingJson(normalize(entry.pricingJson()));
            entity.setRawJson(normalize(entry.rawJson()));
            entity.setFetchedAt(now);
            entity.setUpdatedAt(now);
            views.add(toCatalogView(catalogRepository.save(entity)));
        }
        return views;
    }

    private CatalogStatusView loadCatalogState() {
        ModelSettingEntity setting = settingRepository.findBySettingKey(CATALOG_STATE_KEY).orElse(null);
        int count = (int) catalogRepository.count();
        if (setting == null || !StringUtils.hasText(setting.getSettingValue())) {
            return new CatalogStatusView("EMPTY", null, null, count);
        }
        try {
            CatalogState state = objectMapper.readValue(setting.getSettingValue(), CatalogState.class);
            return new CatalogStatusView(state.status(), state.catalogVersion(),
                    StringUtils.hasText(state.refreshedAt()) ? Instant.parse(state.refreshedAt()) : null, count);
        } catch (JacksonException exception) {
            return new CatalogStatusView("EMPTY", null, null, count);
        }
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

    private static BigDecimal extractUnitCost(String pricingJson) {
        if (!StringUtils.hasText(pricingJson)) {
            return BigDecimal.ZERO.setScale(4);
        }
        try {
            ObjectMapper mapper = new ObjectMapper();
            JsonNode node = mapper.readTree(pricingJson);
            BigDecimal value = extractNumber(node);
            return (value == null ? BigDecimal.ZERO : value).setScale(4, java.math.RoundingMode.HALF_UP);
        } catch (JacksonException exception) {
            return BigDecimal.ZERO.setScale(4);
        }
    }

    private static BigDecimal extractNumber(JsonNode node) {
        if (node == null) return null;
        if (node.isNumber()) return node.decimalValue();
        if (node.isObject()) {
            for (String field : List.of("unitCost", "price", "costCredits", "amount", "cost")) {
                JsonNode child = node.get(field);
                if (child != null && child.isNumber()) return child.decimalValue();
            }
        }
        if (node.isArray() && !node.isEmpty()) return extractNumber(node.get(0));
        return null;
    }

    private ModelTokendanceCatalogEntity requireCatalogEntry(String externalModelId) {
        if (!StringUtils.hasText(externalModelId)) {
            throw new ValidationException("INVALID_EXTERNAL_MODEL", "externalModelId is required.");
        }
        return catalogRepository.findByExternalModelId(externalModelId.trim())
                .orElseThrow(() -> new NotFoundException("TOKENDANCE_CATALOG_MODEL_NOT_FOUND", "TokenDance catalog model was not found."));
    }

    private ModelProviderEntity requireProvider(long providerId) {
        return providerRepository.findById(providerId)
                .orElseThrow(() -> new NotFoundException("MODEL_PROVIDER_NOT_FOUND", "Model provider was not found."));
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

    private static AuthorizationView toAuthorizationView(ModelTokendanceAuthorizationEntity entity, String authorizeUrl) {
        return new AuthorizationView(entity.getId(), entity.getAuthorizationRef(), entity.getProviderId(),
                entity.getStatus(), entity.getCredentialVersion(), entity.getFailureCode(), entity.getExpiresAt(),
                entity.getExchangedAt(), entity.getCreatedAt(), entity.getUpdatedAt(), authorizeUrl);
    }

    private CredentialStatusView toCredentialStatus(long providerId, ModelTokendanceCredentialEntity entity) {
        return new CredentialStatusView(providerId, "ACTIVE".equals(entity.getStatus()),
                entity.getCredentialVersion(), entity.getCredentialHint(), entity.getStatus(),
                entity.getAuthorizedAt(), entity.getRevokedAt(), entity.getRetiredAt(), entity.getUpdatedAt());
    }

    private static PaymentView toPaymentView(ModelTokendancePaymentEntity entity) {
        return new PaymentView(entity.getId(), entity.getProviderId(), entity.getRequestHash(),
                entity.getUpstreamSessionId(), entity.getAmount(), entity.getStatus(), entity.getUserConfirmedAt(),
                entity.getPaymentUrl(), entity.getStatusUrl(), entity.getPaidAt(), entity.getCreatedAt(),
                entity.getUpdatedAt());
    }

    private static TokenDanceCatalogView toCatalogView(ModelTokendanceCatalogEntity entity) {
        return new TokenDanceCatalogView(entity.getId(), entity.getExternalModelId(), entity.getDisplayName(),
                entity.getCapability(), entity.getPricingJson(), entity.getRawJson(), entity.getFetchedAt(),
                entity.getUpdatedAt());
    }

    public record AuthorizationView(long id, String authorizationRef, long providerId, String status,
                                    Integer credentialVersion, String failureCode, Instant expiresAt,
                                    Instant exchangedAt, Instant createdAt, Instant updatedAt, String authorizeUrl) {
    }

    public record CredentialStatusView(long providerId, boolean configured, Integer credentialVersion,
                                       String credentialHint, String status, Instant authorizedAt,
                                       Instant revokedAt, Instant retiredAt, Instant updatedAt) {
    }

    public record TokenDanceBalanceView(long providerId, boolean available, BigDecimal balance,
                                        String currency, String source, String status, Instant checkedAt,
                                        String message) {
    }

    public record PaymentView(long id, long providerId, String requestHash, String upstreamSessionId,
                              int amount, String status, Instant userConfirmedAt, String paymentUrl,
                              String statusUrl, Instant paidAt, Instant createdAt, Instant updatedAt) {
    }

    public record CatalogStatusView(String status, String catalogVersion, Instant refreshedAt, int itemCount) {
    }

    public record TokenDanceCatalogView(long id, String externalModelId, String displayName, String capability,
                                        String pricingJson, String rawJson, Instant fetchedAt, Instant updatedAt) {
    }

    public record CatalogPreviewView(TokenDanceCatalogView item, Long existingModelId, String existingModelCode,
                                     boolean canImport, String note, String protocol) {
    }

    public record ImportedModelView(long id, String modelCode, String displayName, String capability, boolean enabled) {
    }

    public record CatalogImportView(long providerId, int createdCount, int skippedCount,
                                    List<ImportedModelView> created) {
    }

    public record RepairPricingView(long modelId, String modelCode, BigDecimal unitCost, Instant updatedAt) {
    }

    public record AuthorizationStartCommand(String redirectUri, String mode) {
    }

    public record CompleteAuthorizationCommand(String authorizationRef, String authorizationCode) {
    }

    public record PaymentCreateCommand(Integer amount, String requestHash) {
    }

    public record CatalogImportSelection(String externalModelId) {
    }

    public record CatalogImportCommand(Long providerId, String catalogVersion,
                                       List<CatalogImportSelection> selections) {
    }

    public record RepairPricingCommand(Long providerId, String protocol, Long configVersion) {
    }

    public record CatalogSnapshotEntry(String externalModelId, String displayName, String capability,
                                       String pricingJson, String rawJson) {
    }

    public record CatalogState(String status, String catalogVersion, String refreshedAt, int itemCount) {
    }
}
