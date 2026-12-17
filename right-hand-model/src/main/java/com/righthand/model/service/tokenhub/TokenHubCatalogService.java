package com.righthand.model.service.tokenhub;

import com.righthand.communal.page.PageResult;
import com.righthand.model.entity.model.AiModelEntity;
import com.righthand.model.entity.provider.ModelProviderEntity;
import com.righthand.model.repository.model.AiModelRepository;
import com.righthand.model.repository.provider.ModelProviderRepository;
import com.righthand.model.service.ModelPaging;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

@Service
public class TokenHubCatalogService {
    private static final String ONLINE = "online";
    private static final int DISPLAY_NAME_MAX_LENGTH = 128;
    private static final int CAPABILITY_MAX_LENGTH = 32;

    private final TokenHubSdkGateway gateway;
    private final ModelProviderRepository providerRepository;
    private final AiModelRepository modelRepository;
    private final Clock clock;
    private final TransactionTemplate transactionTemplate;

    public TokenHubCatalogService(
            TokenHubSdkGateway gateway,
            ModelProviderRepository providerRepository,
            AiModelRepository modelRepository,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.gateway = gateway;
        this.providerRepository = providerRepository;
        this.modelRepository = modelRepository;
        this.clock = clock;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public PageResult<TokenHubModelView> listModels(long providerId, String modelType, int page, int size) {
        requireTokenHubProvider(providerId);
        PageRequest pageRequest = ModelPaging.of(page, size);
        String normalizedType = StringUtils.hasText(modelType)
                ? TokenHubModelType.require(modelType.strip()).name()
                : null;
        TokenHubModelPage result = gateway.describeModels(normalizedType, pageRequest.getOffset(), size);
        return new PageResult<>(result.items(), page, size, result.total());
    }

    public PageResult<TokenHubEndpointView> listEndpoints(long providerId, int page, int size) {
        requireTokenHubProvider(providerId);
        PageRequest pageRequest = ModelPaging.of(page, size);
        TokenHubEndpointPage result = gateway.describeEndpoints(pageRequest.getOffset(), size);
        return new PageResult<>(result.items(), page, size, result.total());
    }

    public TokenHubSyncResult syncModels(long providerId, TokenHubSyncCommand command) {
        requireTokenHubProvider(providerId);
        String modelType = TokenHubModelType.require(command.modelType().strip()).name();
        String capability = requireCapability(command.capability());
        BigDecimal unitCost = normalizeUnitCost(command.unitCost());
        Set<String> requestedModelIds = requestedModelIds(command.modelIds());
        Map<String, TokenHubModelView> candidateById = new LinkedHashMap<>();
        for (TokenHubModelView view : gateway.describeAllModels(modelType)) {
            if (!StringUtils.hasText(view.modelId())) {
                continue;
            }
            String modelCode = view.modelId().strip();
            if (requestedModelIds != null && !requestedModelIds.contains(modelCode)) {
                continue;
            }
            candidateById.putIfAbsent(modelCode, view);
        }
        int scanned = candidateById.size();
        List<TokenHubModelView> onlineModels = candidateById.values().stream()
                .filter(view -> ONLINE.equals(view.status()))
                .toList();
        int skippedNotOnline = scanned - onlineModels.size();
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                TokenHubSyncResult result = transactionTemplate.execute(status ->
                        importOnlineModels(
                                providerId,
                                onlineModels,
                                scanned,
                                skippedNotOnline,
                                capability,
                                command.enabled(),
                                unitCost));
                return result;
            } catch (DataIntegrityViolationException exception) {
                if (attempt == 1) {
                    throw new ConflictException(
                            "TOKENHUB_MODEL_SYNC_CONFLICT",
                            "A TokenHub model code conflicted with a concurrent change. Retry the synchronization.");
                }
            }
        }
        throw new IllegalStateException("TokenHub synchronization retry loop must return or throw.");
    }

    private TokenHubSyncResult importOnlineModels(
            long providerId,
            List<TokenHubModelView> onlineModels,
            int scanned,
            int skippedNotOnline,
            String capability,
            boolean enabled,
            BigDecimal unitCost) {
        List<String> modelCodes = onlineModels.stream().map(TokenHubCatalogService::modelCode).toList();
        Map<String, AiModelEntity> existingByCode = modelCodes.isEmpty()
                ? Map.of()
                : modelRepository.findByModelCodeIn(modelCodes).stream()
                        .collect(Collectors.toMap(AiModelEntity::getModelCode, Function.identity()));
        Instant now = clock.instant();
        List<AiModelEntity> created = new ArrayList<>();
        List<String> importedModelIds = new ArrayList<>();
        int skippedExisting = 0;
        for (TokenHubModelView view : onlineModels) {
            String modelCode = modelCode(view);
            if (existingByCode.containsKey(modelCode)) {
                skippedExisting++;
                continue;
            }
            created.add(new AiModelEntity(
                    providerId, modelCode, displayName(view), capability, unitCost, enabled, now));
            importedModelIds.add(modelCode);
        }
        modelRepository.saveAll(created);
        modelRepository.flush();
        return new TokenHubSyncResult(
                scanned, created.size(), skippedExisting, skippedNotOnline, importedModelIds);
    }

    private ModelProviderEntity requireTokenHubProvider(long providerId) {
        ModelProviderEntity provider = providerRepository.findById(providerId)
                .orElseThrow(() -> new NotFoundException(
                        "MODEL_PROVIDER_NOT_FOUND", "Model provider was not found."));
        if (!provider.getProtocol().regionMatches(true, 0, "tokenhub", 0, "tokenhub".length())) {
            throw new ValidationException(
                    "NOT_TOKENHUB_PROVIDER", "Model provider does not use a TokenHub protocol.");
        }
        return provider;
    }

    private static String requireCapability(String capability) {
        String normalized = capability == null ? "" : capability.strip();
        if (normalized.isEmpty()) {
            throw new ValidationException("INVALID_TOKENHUB_CAPABILITY", "capability must not be blank.");
        }
        if (normalized.length() > CAPABILITY_MAX_LENGTH) {
            throw new ValidationException(
                    "INVALID_TOKENHUB_CAPABILITY",
                    "capability must be at most " + CAPABILITY_MAX_LENGTH + " characters.");
        }
        return normalized;
    }

    private static BigDecimal normalizeUnitCost(BigDecimal unitCost) {
        if (unitCost.signum() < 0) {
            throw new ValidationException("INVALID_TOKENHUB_UNIT_COST", "unitCost must not be negative.");
        }
        if (unitCost.stripTrailingZeros().scale() > 4) {
            throw new ValidationException(
                    "INVALID_TOKENHUB_UNIT_COST", "unitCost must have at most 4 decimal places.");
        }
        return unitCost.setScale(4, RoundingMode.UNNECESSARY);
    }

    private static Set<String> requestedModelIds(List<String> modelIds) {
        if (modelIds == null || modelIds.isEmpty()) {
            return null;
        }
        Set<String> ids = new HashSet<>();
        for (String modelId : modelIds) {
            if (StringUtils.hasText(modelId)) {
                ids.add(modelId.strip());
            }
        }
        return ids;
    }

    private static String modelCode(TokenHubModelView view) {
        return view.modelId().strip();
    }

    private static String displayName(TokenHubModelView view) {
        String displayName = firstNonBlank(view.displayName(), view.modelName(), view.modelId());
        return truncate(displayName.strip(), DISPLAY_NAME_MAX_LENGTH);
    }

    private static String firstNonBlank(String... candidates) {
        for (String candidate : candidates) {
            if (StringUtils.hasText(candidate)) {
                return candidate;
            }
        }
        return "";
    }

    private static String truncate(String value, int maxLength) {
        if (value.codePointCount(0, value.length()) <= maxLength) {
            return value;
        }
        return value.substring(0, value.offsetByCodePoints(0, maxLength));
    }
}
