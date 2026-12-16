package com.righthand.generation.service;

import com.righthand.asset.service.AssetService;
import com.righthand.billing.service.BillingService;
import com.righthand.generation.infrastructure.persistence.GenerationTaskEventEntity;
import com.righthand.generation.infrastructure.persistence.GenerationTaskEventRepository;
import com.righthand.generation.infrastructure.persistence.ImageGenerationTaskEntity;
import com.righthand.generation.infrastructure.persistence.ImageGenerationTaskRepository;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.model.service.ImageModelSpec;
import com.righthand.model.service.ModelCatalogService;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.ForbiddenException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class ImageGenerationService {
    private static final int MAX_PROMPT_CHARS = 4000;
    private static final int MAX_EVENT_LIMIT = 200;
    public static final String CANCELLED_ERROR_CODE = "GENERATION_CANCELLED";
    private static final String CANCELLED_ERROR_MESSAGE = "Image generation task was cancelled.";

    private final ImageGenerationTaskRepository taskRepository;
    private final GenerationTaskEventRepository eventRepository;
    private final ModelCatalogService modelCatalogService;
    private final BillingService billingService;
    private final AssetService assetService;
    private final GenerationEventService eventService;
    private final ImageGenerationTargetGuard targetGuard;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public ImageGenerationService(
            ImageGenerationTaskRepository taskRepository,
            GenerationTaskEventRepository eventRepository,
            ModelCatalogService modelCatalogService,
            BillingService billingService,
            AssetService assetService,
            GenerationEventService eventService,
            ImageGenerationTargetGuard targetGuard,
            ApplicationEventPublisher eventPublisher,
            ObjectMapper objectMapper,
            Clock clock) {
        this.taskRepository = taskRepository;
        this.eventRepository = eventRepository;
        this.modelCatalogService = modelCatalogService;
        this.billingService = billingService;
        this.assetService = assetService;
        this.eventService = eventService;
        this.targetGuard = targetGuard;
        this.eventPublisher = eventPublisher;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional
    public ImageGenerationView submit(SubmitImageGenerationCommand command, LocalPrincipal actor) {
        SubmitImageGenerationCommand normalized = validateAndNormalize(command);
        String requestHash = hash(normalized);
        Optional<ImageGenerationTaskEntity> existing = taskRepository
                .findByOwnerUserIdAndIdempotencyKey(actor.id(), normalized.idempotencyKey());
        if (existing.isPresent()) {
            if (!existing.get().getRequestHash().equals(requestHash)) {
                throw new ConflictException(
                        "IDEMPOTENCY_KEY_CONFLICT",
                        "The idempotency key was already used with a different request.");
            }
            return toView(existing.get());
        }

        Long projectId = null;
        if (normalized.workspaceId() != null) {
            GenerationTarget target = targetGuard.requireTarget(
                    normalized.workspaceId(), normalized.nodeId(), actor);
            projectId = target.projectId();
        }

        ImageModelSpec model = modelCatalogService.requireImageModel(normalized.modelCode());
        BigDecimal unitCost = model.unitCost() == null
                ? BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP)
                : model.unitCost().setScale(4, RoundingMode.HALF_UP);
        Instant now = clock.instant();
        String traceId = "gen_" + UUID.randomUUID().toString().replace("-", "");
        ImageGenerationTaskEntity task = new ImageGenerationTaskEntity(
                actor.id(),
                model.modelId(),
                model.modelCode(),
                normalized.prompt(),
                normalized.size(),
                normalized.idempotencyKey(),
                requestHash,
                unitCost,
                traceId,
                now,
                projectId,
                normalized.workspaceId(),
                normalized.nodeId());
        task = taskRepository.saveAndFlush(task);
        if (unitCost.signum() > 0) {
            billingService.reserve(actor.id(), task.getId(), traceId, unitCost);
        }
        task.markFrozen(unitCost, now);
        taskRepository.save(task);
        eventService.append(task.getId(), "CREATED", now);
        return toView(task);
    }

    @Transactional(readOnly = true)
    public ImageGenerationView getTask(long taskId, LocalPrincipal actor) {
        ImageGenerationTaskEntity task = requireTask(taskId);
        assertCanRead(task, actor);
        return toView(task);
    }

    @Transactional
    public ImageGenerationView cancel(long taskId, LocalPrincipal actor) {
        ImageGenerationTaskEntity task = taskRepository.findByIdForUpdate(taskId)
                .orElseThrow(() -> new NotFoundException(
                        "GENERATION_TASK_NOT_FOUND", "Image generation task was not found."));
        assertCanRead(task, actor);
        if ("CANCELLED".equals(task.getStatus())
                || "SUCCEEDED".equals(task.getStatus())
                || "FAILED".equals(task.getStatus())) {
            return toView(task);
        }
        Instant now = clock.instant();
        if ("FROZEN".equals(task.getBillingStatus())) {
            if (task.getFrozenAmount().signum() > 0) {
                billingService.refund(
                        task.getOwnerUserId(),
                        task.getId(),
                        task.getBillingTraceId(),
                        task.getFrozenAmount());
            }
            task.markRefunded(now);
        }
        task.markCancelled(CANCELLED_ERROR_CODE, CANCELLED_ERROR_MESSAGE, now);
        taskRepository.save(task);
        eventService.append(task.getId(), "CANCELLED", now);
        eventPublisher.publishEvent(new ImageGenerationCancelledEvent(
                task.getId(),
                task.getOwnerUserId(),
                CANCELLED_ERROR_CODE,
                CANCELLED_ERROR_MESSAGE,
                now));
        return toView(task);
    }

    @Transactional(readOnly = true)
    public GenerationEventFeed listEvents(long taskId, long afterSeq, int limit, LocalPrincipal actor) {
        ImageGenerationTaskEntity task = requireTask(taskId);
        assertCanRead(task, actor);
        if (afterSeq < 0) {
            throw new ValidationException("INVALID_AFTER_SEQ", "afterSeq must not be negative.");
        }
        if (limit < 1 || limit > MAX_EVENT_LIMIT) {
            throw new ValidationException("INVALID_LIMIT", "Limit must be between 1 and 200.");
        }
        List<GenerationTaskEventEntity> events = eventRepository
                .findByTaskIdAndSeqGreaterThanOrderBySeqAsc(taskId, afterSeq, PageRequest.of(0, limit + 1));
        boolean hasMore = events.size() > limit;
        List<GenerationEventView> items = events.stream()
                .limit(limit)
                .map(event -> new GenerationEventView(event.getSeq(), event.getEventType(), event.getCreatedAt()))
                .toList();
        long lastSeq = items.isEmpty() ? afterSeq : items.getLast().seq();
        return new GenerationEventFeed(items, lastSeq, hasMore);
    }

    private ImageGenerationTaskEntity requireTask(long taskId) {
        return taskRepository.findById(taskId)
                .orElseThrow(() -> new NotFoundException("GENERATION_TASK_NOT_FOUND", "Image generation task was not found."));
    }

    private static void assertCanRead(ImageGenerationTaskEntity task, LocalPrincipal actor) {
        if (!actor.isAdmin() && task.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException("GENERATION_ACCESS_DENIED", "You do not have access to this generation task.");
        }
    }

    private SubmitImageGenerationCommand validateAndNormalize(SubmitImageGenerationCommand command) {
        if (command == null) {
            throw new ValidationException("INVALID_REQUEST", "Image generation request is required.");
        }
        if (!StringUtils.hasText(command.modelCode()) || command.modelCode().trim().length() > 128) {
            throw new ValidationException("INVALID_MODEL_CODE", "modelCode is required and must not exceed 128 characters.");
        }
        if (!StringUtils.hasText(command.prompt()) || command.prompt().length() > MAX_PROMPT_CHARS) {
            throw new ValidationException("INVALID_PROMPT", "prompt is required and must not exceed 4000 characters.");
        }
        if (!StringUtils.hasText(command.size()) || command.size().trim().length() > 32) {
            throw new ValidationException("INVALID_SIZE", "size is required and must not exceed 32 characters.");
        }
        if (!StringUtils.hasText(command.idempotencyKey()) || command.idempotencyKey().trim().length() > 128) {
            throw new ValidationException("INVALID_IDEMPOTENCY_KEY", "Idempotency key is required and must not exceed 128 characters.");
        }
        if ((command.workspaceId() == null) != (command.nodeId() == null)) {
            throw new ValidationException(
                    "INVALID_GENERATION_TARGET",
                    "workspaceId and nodeId must be provided together.");
        }
        Long workspaceId = null;
        String nodeId = null;
        if (command.workspaceId() != null) {
            if (command.workspaceId() <= 0) {
                throw new ValidationException("INVALID_WORKSPACE_ID", "workspaceId must be positive.");
            }
            if (!StringUtils.hasText(command.nodeId()) || command.nodeId().trim().length() > 128) {
                throw new ValidationException(
                        "INVALID_NODE_ID",
                        "nodeId is required and must not exceed 128 characters.");
            }
            workspaceId = command.workspaceId();
            nodeId = command.nodeId().trim();
        }
        return new SubmitImageGenerationCommand(
                command.modelCode().trim(),
                command.prompt(),
                command.size().trim(),
                command.idempotencyKey().trim(),
                workspaceId,
                nodeId);
    }

    private ImageGenerationView toView(ImageGenerationTaskEntity task) {
        String resultUrl = null;
        if (task.getResultAssetId() != null) {
            resultUrl = assetService.getAsset(task.getResultAssetId()).url();
        }
        return new ImageGenerationView(
                task.getId(),
                task.getOwnerUserId(),
                task.getModelCode(),
                task.getPrompt(),
                task.getSize(),
                task.getStatus(),
                task.getBillingStatus(),
                task.getUnitCost(),
                task.getFrozenAmount(),
                task.getActualCost(),
                task.getResultAssetId(),
                resultUrl,
                task.getErrorCode(),
                task.getErrorMessage(),
                task.getAttemptCount(),
                task.getCreatedAt(),
                task.getUpdatedAt(),
                task.getWorkspaceId(),
                task.getNodeId());
    }

    private String hash(SubmitImageGenerationCommand command) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(
                    objectMapper.writeValueAsString(command).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException | JacksonException exception) {
            throw new IllegalStateException("Image generation request hash could not be calculated.", exception);
        }
    }
}
