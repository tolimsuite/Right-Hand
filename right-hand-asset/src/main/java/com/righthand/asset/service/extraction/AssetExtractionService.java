package com.righthand.asset.service.extraction;

import com.righthand.asset.entity.asset.AssetEntity;
import com.righthand.asset.entity.extraction.AssetExtractionGenerationEntity;
import com.righthand.asset.entity.extraction.AssetExtractionJobEntity;
import com.righthand.asset.repository.asset.AssetRepository;
import com.righthand.asset.repository.extraction.AssetExtractionGenerationRepository;
import com.righthand.asset.repository.extraction.AssetExtractionJobRepository;
import com.righthand.asset.service.AssetPaging;
import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.support.error.DomainException;
import com.righthand.support.error.ForbiddenException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class AssetExtractionService {
    public static final String JOB_PARALLEL_EXTRACT = "PARALLEL_EXTRACT";
    public static final String JOB_FORM_GENERATE = "FORM_GENERATE";
    public static final String JOB_FORM_IMAGE = "FORM_IMAGE";
    public static final String JOB_CARD_IMAGE = "CARD_IMAGE";
    public static final String JOB_MULTI_VIEW_IMAGE = "MULTI_VIEW_IMAGE";
    public static final String JOB_EDIT_CHAT_IMAGE = "EDIT_CHAT_IMAGE";
    private static final Set<String> EXTRACT_TYPES = Set.of("character", "scene", "prop");
    private static final Set<String> EXTRACT_SCOPES = Set.of("EPISODE_INCREMENTAL", "PROJECT_FULL");
    private static final Set<String> JOB_TYPES = Set.of(
            JOB_PARALLEL_EXTRACT,
            JOB_FORM_GENERATE,
            JOB_FORM_IMAGE,
            JOB_CARD_IMAGE,
            JOB_MULTI_VIEW_IMAGE,
            JOB_EDIT_CHAT_IMAGE);

    private final AssetExtractionJobRepository jobRepository;
    private final AssetExtractionGenerationRepository generationRepository;
    private final AssetRepository assetRepository;
    private final List<AssetExtractionGenerationPort> generationPorts;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final TransactionTemplate requiresNewTransaction;

    public AssetExtractionService(
            AssetExtractionJobRepository jobRepository,
            AssetExtractionGenerationRepository generationRepository,
            AssetRepository assetRepository,
            List<AssetExtractionGenerationPort> generationPorts,
            ObjectMapper objectMapper,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.jobRepository = jobRepository;
        this.generationRepository = generationRepository;
        this.assetRepository = assetRepository;
        this.generationPorts = List.copyOf(generationPorts);
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.requiresNewTransaction = new TransactionTemplate(transactionManager);
        this.requiresNewTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Transactional(readOnly = true)
    public ExtractionEstimateView estimate(LocalPrincipal actor, EstimateCommand command) {
        if (command == null) {
            throw new ValidationException("INVALID_ASSET_EXTRACTION", "Asset extraction request is required.");
        }
        List<String> extractTypes = normalizeExtractTypes(command.extractTypes());
        String extractScope = normalizeScope(command.extractScope());
        long existingAssets = assetRepository.countByOwnerUserIdAndDeletedAtIsNull(actor.id());
        return new ExtractionEstimateView(
                command.projectId(),
                command.episodeId(),
                extractTypes,
                extractScope,
                extractTypes.size(),
                existingAssets,
                Boolean.TRUE.equals(command.overwrite()),
                "Estimate is derived from requested extraction types and existing asset count;"
                        + " script analysis and billing pricing are not configured.");
    }

    @Transactional
    public ExtractionJobView submitParallel(LocalPrincipal actor, ParallelExtractCommand command) {
        if (command == null) {
            throw new ValidationException("INVALID_ASSET_EXTRACTION", "Asset extraction request is required.");
        }
        List<String> extractTypes = normalizeExtractTypes(command.extractTypes());
        String extractScope = normalizeScope(command.extractScope());
        validateMap(command.agentCodes(), "agentCodes");
        validateMap(command.modelCodes(), "modelCodes");
        Instant now = clock.instant();
        AssetExtractionJobEntity job = jobRepository.save(new AssetExtractionJobEntity(
                actor.id(),
                JOB_PARALLEL_EXTRACT,
                command.projectId(),
                command.episodeId(),
                json(command),
                now));
        job.markPending(
                "ASSET_EXTRACTION_EXECUTOR_UNAVAILABLE",
                "Parallel extraction has no configured executor; the job is persisted for later processing.",
                now);
        return toView(jobRepository.save(job));
    }

    @Transactional
    public ExtractionJobView submitFormGenerate(LocalPrincipal actor, FormGenerateCommand command) {
        if (command == null) {
            throw new ValidationException("INVALID_ASSET_EXTRACTION", "Form generation request is required.");
        }
        List<Long> assetIds = requireIds(command.assetIds(), "assetIds");
        requireAssets(actor, assetIds);
        validateOptionalText(command.agentCode(), 128, "agentCode");
        validateOptionalText(command.modelCode(), 128, "modelCode");
        Instant now = clock.instant();
        AssetExtractionJobEntity job = jobRepository.save(new AssetExtractionJobEntity(
                actor.id(), JOB_FORM_GENERATE, null, null, json(command), now));
        job.markPending(
                "ASSET_EXTRACTION_EXECUTOR_UNAVAILABLE",
                "Form description generation requires a text generation executor that is not configured.",
                now);
        return toView(jobRepository.save(job));
    }

    @Transactional
    public ExtractionJobView submitFormImage(LocalPrincipal actor, FormImageCommand command) {
        if (command == null) {
            throw new ValidationException("INVALID_ASSET_EXTRACTION", "Form image request is required.");
        }
        List<Long> formIds = requireIds(command.formIds(), "formIds");
        String modelCode = requireModelCode(command.modelCode());
        validateOptionalText(command.agentCode(), 128, "agentCode");
        validateOptionalText(command.resolution(), 32, "resolution");
        validateOptionalText(command.aspectRatio(), 32, "aspectRatio");
        Instant now = clock.instant();
        AssetExtractionJobEntity job = jobRepository.save(new AssetExtractionJobEntity(
                actor.id(), JOB_FORM_IMAGE, null, null, json(command), now));
        List<GenerationTarget> targets = formIds.stream()
                .map(id -> new GenerationTarget("form:" + id, "Create a form reference image for form " + id + "."))
                .toList();
        dispatchImages(job, actor, targets, modelCode, resolveSize(null, command.aspectRatio()), now);
        return toView(jobRepository.save(job));
    }

    @Transactional
    public ExtractionJobView submitCardImage(LocalPrincipal actor, CardImageCommand command) {
        if (command == null) {
            throw new ValidationException("INVALID_ASSET_EXTRACTION", "Card image request is required.");
        }
        List<Long> imageIds = requireIds(command.imageIds(), "imageIds");
        String modelCode = requireModelCode(command.modelCode());
        validateOptionalText(command.agentCode(), 128, "agentCode");
        validateOptionalText(command.resolution(), 32, "resolution");
        validateOptionalText(command.aspectRatio(), 32, "aspectRatio");
        Instant now = clock.instant();
        AssetExtractionJobEntity job = jobRepository.save(new AssetExtractionJobEntity(
                actor.id(), JOB_CARD_IMAGE, null, null, json(command), now));
        List<GenerationTarget> targets = imageIds.stream()
                .map(id -> new GenerationTarget(
                        "image:" + id, "Create a character setting card image for reference image " + id + "."))
                .toList();
        dispatchImages(job, actor, targets, modelCode, resolveSize(null, command.aspectRatio()), now);
        return toView(jobRepository.save(job));
    }

    @Transactional
    public ExtractionJobView submitMultiViewImage(LocalPrincipal actor, MultiViewImageCommand command) {
        if (command == null) {
            throw new ValidationException("INVALID_ASSET_EXTRACTION", "Multi-view image request is required.");
        }
        if (command.formId() == null || command.formId() <= 0) {
            throw new ValidationException("INVALID_FORM_ID", "formId is required and must be positive.");
        }
        String modelCode = requireModelCode(command.modelCode());
        validateOptionalText(command.imageUrl(), 1024, "imageUrl");
        validateOptionalText(command.anglePrompt(), 4000, "anglePrompt");
        validateOptionalText(command.aspectRatio(), 32, "aspectRatio");
        Instant now = clock.instant();
        AssetExtractionJobEntity job = jobRepository.save(new AssetExtractionJobEntity(
                actor.id(), JOB_MULTI_VIEW_IMAGE, null, null, json(command), now));
        String prompt = StringUtils.hasText(command.anglePrompt())
                ? command.anglePrompt()
                : "Create an additional angle view for form " + command.formId() + ".";
        dispatchImages(
                job,
                actor,
                List.of(new GenerationTarget("form:" + command.formId() + ":view", prompt)),
                modelCode,
                resolveSize(null, command.aspectRatio()),
                now);
        return toView(jobRepository.save(job));
    }

    @Transactional
    public ExtractionJobView submitEditChatImage(LocalPrincipal actor, EditChatImageCommand command) {
        if (command == null) {
            throw new ValidationException("INVALID_ASSET_EXTRACTION", "Edit chat image request is required.");
        }
        if (command.formId() == null || command.formId() <= 0) {
            throw new ValidationException("INVALID_FORM_ID", "formId is required and must be positive.");
        }
        if (!StringUtils.hasText(command.prompt()) || command.prompt().length() > 4000) {
            throw new ValidationException(
                    "INVALID_GENERATION_PROMPT", "prompt is required and must not exceed 4000 characters.");
        }
        String modelCode = requireModelCode(command.modelCode());
        validateOptionalText(command.genMode(), 32, "genMode");
        validateOptionalText(command.aspectRatio(), 32, "aspectRatio");
        validateOptionalText(command.size(), 32, "size");
        int imageCount = command.imageCount() == null ? 1 : command.imageCount();
        if (imageCount < 1 || imageCount > 8) {
            throw new ValidationException("INVALID_IMAGE_COUNT", "imageCount must be between 1 and 8.");
        }
        if (command.referenceImages() != null) {
            if (command.referenceImages().size() > 10) {
                throw new ValidationException(
                        "INVALID_REFERENCE_IMAGES", "At most 10 reference images may be provided.");
            }
            for (String reference : command.referenceImages()) {
                validateOptionalText(reference, 1024, "referenceImages");
            }
        }
        Instant now = clock.instant();
        AssetExtractionJobEntity job = jobRepository.save(new AssetExtractionJobEntity(
                actor.id(), JOB_EDIT_CHAT_IMAGE, null, null, json(command), now));
        List<GenerationTarget> targets = new ArrayList<>();
        for (int index = 0; index < imageCount; index++) {
            targets.add(new GenerationTarget(
                    "form:" + command.formId() + ":edit:" + index, command.prompt()));
        }
        dispatchImages(job, actor, targets, modelCode, resolveSize(command.size(), command.aspectRatio()), now);
        return toView(jobRepository.save(job));
    }

    @Transactional(readOnly = true)
    public ExtractionJobView getJob(long jobId, LocalPrincipal actor) {
        AssetExtractionJobEntity job = jobRepository.findById(jobId)
                .orElseThrow(() -> new NotFoundException(
                        "ASSET_EXTRACTION_JOB_NOT_FOUND", "Asset extraction job was not found."));
        if (!actor.isMgt() && job.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException(
                    "ASSET_EXTRACTION_ACCESS_DENIED", "You do not have access to this extraction job.");
        }
        return toView(job);
    }

    @Transactional(readOnly = true)
    public PageResult<ExtractionJobView> listJobs(
            LocalPrincipal actor, int page, int size, String jobType, String status) {
        AssetPaging.validate(page, size);
        String type = StringUtils.hasText(jobType) ? jobType.trim().toUpperCase(Locale.ROOT) : null;
        if (type != null && !JOB_TYPES.contains(type)) {
            throw new ValidationException("INVALID_EXTRACTION_JOB_TYPE", "Extraction job type is not supported.");
        }
        String normalizedStatus = StringUtils.hasText(status) ? status.trim().toUpperCase(Locale.ROOT) : null;
        Page<AssetExtractionJobEntity> result = jobRepository.search(
                actor.id(), type, normalizedStatus, PageRequest.of(page, size));
        return new PageResult<>(
                result.getContent().stream().map(this::toView).toList(),
                page,
                size,
                result.getTotalElements());
    }

    @Transactional
    public void recordGenerationCompleted(long generationTaskId, long resultAssetId) {
        List<AssetExtractionGenerationEntity> links =
                generationRepository.findByGenerationTaskId(generationTaskId);
        if (links.isEmpty()) {
            return;
        }
        Instant now = clock.instant();
        Set<Long> jobIds = new LinkedHashSet<>();
        for (AssetExtractionGenerationEntity link : links) {
            link.markSucceeded(resultAssetId, now);
            jobIds.add(link.getJobId());
        }
        for (Long jobId : jobIds) {
            refreshJob(jobId, now);
        }
    }

    @Transactional
    public void recordGenerationFailed(long generationTaskId, String errorCode) {
        List<AssetExtractionGenerationEntity> links =
                generationRepository.findByGenerationTaskId(generationTaskId);
        if (links.isEmpty()) {
            return;
        }
        Instant now = clock.instant();
        String code = truncate(errorCode == null ? "GENERATION_FAILED" : errorCode, 64);
        Set<Long> jobIds = new LinkedHashSet<>();
        for (AssetExtractionGenerationEntity link : links) {
            if (!"SUCCEEDED".equals(link.getStatus())) {
                link.markFailed(code, now);
            }
            jobIds.add(link.getJobId());
        }
        for (Long jobId : jobIds) {
            refreshJob(jobId, now);
        }
    }

    private void refreshJob(long jobId, Instant now) {
        AssetExtractionJobEntity job = jobRepository.findById(jobId).orElse(null);
        if (job == null || "SUCCEEDED".equals(job.getStatus()) || "FAILED".equals(job.getStatus())) {
            return;
        }
        List<AssetExtractionGenerationEntity> links = generationRepository.findByJobIdOrderByIdAsc(jobId);
        if (links.isEmpty()) {
            return;
        }
        if (links.stream().anyMatch(link -> "FAILED".equals(link.getStatus()))) {
            job.markFailed(
                    "ASSET_GENERATION_FAILED", "One or more image generation tasks failed.", now);
            jobRepository.save(job);
            return;
        }
        if (links.stream().allMatch(link -> "SUCCEEDED".equals(link.getStatus()))) {
            List<Long> resultAssetIds = links.stream().map(AssetExtractionGenerationEntity::getResultAssetId).toList();
            job.markSucceeded(json(resultAssetIds), now);
            jobRepository.save(job);
        }
    }

    private void dispatchImages(
            AssetExtractionJobEntity job,
            LocalPrincipal actor,
            List<GenerationTarget> targets,
            String modelCode,
            String size,
            Instant now) {
        if (generationPorts.isEmpty()) {
            job.markPending(
                    "ASSET_GENERATION_UNAVAILABLE",
                    "Image generation dispatch is not configured; the job is persisted for later processing.",
                    now);
            return;
        }
        AssetExtractionGenerationPort port = generationPorts.get(0);
        List<Long> taskIds = new ArrayList<>();
        for (int index = 0; index < targets.size(); index++) {
            GenerationTarget target = targets.get(index);
            int taskIndex = index;
            try {
                Long submittedTaskId = requiresNewTransaction.execute(status -> port.submitImageGeneration(
                        actor,
                        new AssetExtractionGenerationPort.AssetExtractionGenerationRequest(
                                modelCode,
                                target.prompt(),
                                size,
                                "asset-extraction-" + job.getId() + "-" + taskIndex)));
                long taskId = java.util.Objects.requireNonNull(submittedTaskId);
                generationRepository.save(new AssetExtractionGenerationEntity(
                        job.getId(), taskId, target.itemKey(), now));
                taskIds.add(taskId);
            } catch (DomainException exception) {
                job.markFailed(
                        "ASSET_GENERATION_SUBMISSION_FAILED",
                        truncate("Image generation submission failed: " + exception.code() + ".", 500),
                        now);
                return;
            }
        }
        job.markDispatched(json(taskIds), now);
    }

    private ExtractionJobView toView(AssetExtractionJobEntity job) {
        List<Long> generationTaskIds = generationRepository.findByJobIdOrderByIdAsc(job.getId()).stream()
                .map(AssetExtractionGenerationEntity::getGenerationTaskId)
                .toList();
        return new ExtractionJobView(
                job.getId(),
                job.getOwnerUserId(),
                job.getJobType(),
                job.getStatus(),
                job.getProjectId(),
                job.getEpisodeId(),
                job.getInputSnapshot(),
                job.getResultData(),
                job.getErrorCode(),
                job.getErrorMessage(),
                generationTaskIds,
                job.getCreatedAt(),
                job.getUpdatedAt(),
                job.getFinishedAt());
    }

    private void requireAssets(LocalPrincipal actor, List<Long> assetIds) {
        for (Long assetId : assetIds) {
            AssetEntity asset = assetRepository.findById(assetId)
                    .orElseThrow(() -> new NotFoundException("ASSET_NOT_FOUND", "Asset was not found."));
            if (asset.isDeleted()) {
                throw new NotFoundException("ASSET_NOT_FOUND", "Asset was not found.");
            }
            if (!actor.isMgt() && asset.getOwnerUserId() != actor.id()) {
                throw new ForbiddenException("ASSET_ACCESS_DENIED", "You do not have access to this asset.");
            }
        }
    }

    private static List<String> normalizeExtractTypes(List<String> extractTypes) {
        if (extractTypes == null || extractTypes.isEmpty()) {
            return List.of("character", "scene", "prop");
        }
        LinkedHashSet<String> normalized = new LinkedHashSet<>();
        for (String type : extractTypes) {
            if (!StringUtils.hasText(type)) {
                throw new ValidationException(
                        "INVALID_EXTRACT_TYPE", "Extraction types must not contain blank values.");
            }
            String candidate = type.trim().toLowerCase(Locale.ROOT);
            if (!EXTRACT_TYPES.contains(candidate)) {
                throw new ValidationException("INVALID_EXTRACT_TYPE", "Extraction type is not supported.");
            }
            normalized.add(candidate);
        }
        return List.copyOf(normalized);
    }

    private static String normalizeScope(String scope) {
        if (!StringUtils.hasText(scope)) {
            return "EPISODE_INCREMENTAL";
        }
        String normalized = scope.trim().toUpperCase(Locale.ROOT);
        if (!EXTRACT_SCOPES.contains(normalized)) {
            throw new ValidationException("INVALID_EXTRACT_SCOPE", "Extraction scope is not supported.");
        }
        return normalized;
    }

    private static List<Long> requireIds(List<Long> ids, String field) {
        if (ids == null || ids.isEmpty()) {
            throw new ValidationException("INVALID_" + field.toUpperCase(Locale.ROOT), field + " must not be empty.");
        }
        if (ids.size() > 100) {
            throw new ValidationException("INVALID_" + field.toUpperCase(Locale.ROOT), field + " must not exceed 100 ids.");
        }
        Set<Long> seen = new HashSet<>();
        for (Long id : ids) {
            if (id == null || id <= 0) {
                throw new ValidationException("INVALID_" + field.toUpperCase(Locale.ROOT), field + " contains an invalid id.");
            }
            if (!seen.add(id)) {
                throw new ValidationException("INVALID_" + field.toUpperCase(Locale.ROOT), field + " contains duplicate ids.");
            }
        }
        return List.copyOf(ids);
    }

    private static String requireModelCode(String modelCode) {
        if (!StringUtils.hasText(modelCode) || modelCode.trim().length() > 128) {
            throw new ValidationException(
                    "INVALID_MODEL_CODE", "modelCode is required and must not exceed 128 characters.");
        }
        return modelCode.trim();
    }

    private static void validateOptionalText(String value, int maxLength, String field) {
        if (value != null && value.length() > maxLength) {
            throw new ValidationException(
                    "INVALID_ASSET_EXTRACTION_FIELD", field + " must not exceed " + maxLength + " characters.");
        }
    }

    private static void validateMap(Map<String, String> values, String field) {
        if (values == null) {
            return;
        }
        if (values.size() > 20) {
            throw new ValidationException("INVALID_" + field.toUpperCase(Locale.ROOT), field + " has too many entries.");
        }
        for (Map.Entry<String, String> entry : values.entrySet()) {
            if (!StringUtils.hasText(entry.getKey()) || entry.getKey().length() > 64
                    || entry.getValue() == null || entry.getValue().length() > 128) {
                throw new ValidationException(
                        "INVALID_" + field.toUpperCase(Locale.ROOT), field + " contains an invalid entry.");
            }
        }
    }

    private static String resolveSize(String size, String aspectRatio) {
        if (StringUtils.hasText(size)) {
            return size.trim();
        }
        if (StringUtils.hasText(aspectRatio)) {
            return aspectRatio.trim();
        }
        return "1024x1024";
    }

    private static String truncate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Asset extraction payload could not be serialized.", exception);
        }
    }

    private record GenerationTarget(String itemKey, String prompt) {
    }

    public record EstimateCommand(
            Long projectId,
            Long episodeId,
            List<String> extractTypes,
            String extractScope,
            Boolean overwrite) {
    }

    public record ParallelExtractCommand(
            Long projectId,
            Long episodeId,
            List<String> extractTypes,
            String extractScope,
            Map<String, String> agentCodes,
            Map<String, String> modelCodes,
            Boolean overwrite) {
    }

    public record FormGenerateCommand(List<Long> assetIds, String agentCode, String modelCode) {
    }

    public record FormImageCommand(
            List<Long> formIds, String agentCode, String modelCode, String resolution, String aspectRatio) {
    }

    public record CardImageCommand(
            List<Long> imageIds, String agentCode, String modelCode, String resolution, String aspectRatio) {
    }

    public record MultiViewImageCommand(
            Long formId, String imageUrl, String anglePrompt, String modelCode, String aspectRatio) {
    }

    public record EditChatImageCommand(
            Long formId,
            String genMode,
            List<String> referenceImages,
            String prompt,
            String modelCode,
            String aspectRatio,
            String size,
            Integer imageCount) {
    }

    public record ExtractionEstimateView(
            Long projectId,
            Long episodeId,
            List<String> extractTypes,
            String extractScope,
            int requestedTypeCount,
            long existingAssetCount,
            boolean overwrite,
            String note) {
    }

    public record ExtractionJobView(
            long id,
            long ownerUserId,
            String jobType,
            String status,
            Long projectId,
            Long episodeId,
            String inputSnapshot,
            String resultData,
            String errorCode,
            String errorMessage,
            List<Long> generationTaskIds,
            Instant createdAt,
            Instant updatedAt,
            Instant finishedAt) {
    }
}
