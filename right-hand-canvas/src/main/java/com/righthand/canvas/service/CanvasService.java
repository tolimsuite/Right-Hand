package com.righthand.canvas.service;

import com.righthand.canvas.infrastructure.persistence.CanvasObjectEntity;
import com.righthand.canvas.infrastructure.persistence.CanvasObjectRepository;
import com.righthand.canvas.infrastructure.persistence.CanvasOperationEntity;
import com.righthand.canvas.infrastructure.persistence.CanvasOperationRepository;
import com.righthand.communal.event.ImageGenerationCompletedEvent;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.project.service.WorkspaceAccessService;
import com.righthand.project.service.WorkspaceSnapshot;
import com.righthand.realtime.RealtimeChannels;
import com.righthand.realtime.RealtimeHub;
import com.righthand.realtime.RealtimeSignal;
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
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class CanvasService {
    private static final int MAX_MUTATIONS = 50;
    private static final int MAX_CHANGE_LIMIT = 200;

    private final WorkspaceAccessService workspaceAccessService;
    private final CanvasObjectRepository objectRepository;
    private final CanvasOperationRepository operationRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final RealtimeHub realtimeHub;

    public CanvasService(
            WorkspaceAccessService workspaceAccessService,
            CanvasObjectRepository objectRepository,
            CanvasOperationRepository operationRepository,
            ObjectMapper objectMapper,
            Clock clock,
            RealtimeHub realtimeHub) {
        this.workspaceAccessService = workspaceAccessService;
        this.objectRepository = objectRepository;
        this.operationRepository = operationRepository;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.realtimeHub = realtimeHub;
    }

    @Transactional(readOnly = true)
    public WorkspaceLoad load(long workspaceId, LocalPrincipal actor) {
        WorkspaceSnapshot workspace = workspaceAccessService.requireReadable(workspaceId, actor);
        List<CanvasObjectView> objects = objectRepository
                .findByWorkspaceIdAndDeletedFalseOrderByIdAsc(workspaceId)
                .stream()
                .map(CanvasService::toView)
                .toList();
        return new WorkspaceLoad(
                workspace.id(),
                workspace.projectId(),
                workspace.title(),
                workspace.revision(),
                workspace.eventSeq(),
                objects);
    }

    @Transactional
    public OperationResult applyOperation(long workspaceId, ApplyOperationCommand command, LocalPrincipal actor) {
        String operationId = validateCommand(command);
        ApplyOperationCommand normalized = new ApplyOperationCommand(operationId, command.mutations());
        String requestHash = hash(normalized);
        workspaceAccessService.lockForMutation(workspaceId, actor);

        Optional<CanvasOperationEntity> existing = operationRepository
                .findByWorkspaceIdAndOperationId(workspaceId, operationId);
        if (existing.isPresent()) {
            if (!existing.get().getRequestHash().equals(requestHash)) {
                throw new ConflictException(
                        "OPERATION_ID_CONFLICT",
                        "The operation id was already used with a different request.");
            }
            return readResult(existing.get());
        }

        Instant now = clock.instant();
        List<CanvasObjectView> changed = new ArrayList<>();
        for (CanvasMutation mutation : normalized.mutations()) {
            CanvasObjectEntity entity = objectRepository
                    .findByWorkspaceIdAndObjectId(workspaceId, mutation.objectId().trim())
                    .orElse(null);
            if (mutation.action() == MutationAction.DELETE) {
                if (entity == null) {
                    throw new NotFoundException("CANVAS_OBJECT_NOT_FOUND", "Canvas object was not found.");
                }
                entity.markDeleted(actor.id(), now);
                objectRepository.save(entity);
                changed.add(toView(entity));
                continue;
            }
            CanvasObjectContent content = mutation.content();
            if (entity == null) {
                entity = new CanvasObjectEntity(
                        workspaceId,
                        mutation.objectId().trim(),
                        mutation.objectType().trim(),
                        content.title(),
                        content.text(),
                        content.prompt(),
                        content.assetId(),
                        content.x(),
                        content.y(),
                        content.width(),
                        content.height(),
                        actor.id(),
                        now);
            } else {
                entity.update(
                        mutation.objectType().trim(),
                        content.title(),
                        content.text(),
                        content.prompt(),
                        content.assetId(),
                        content.x(),
                        content.y(),
                        content.width(),
                        content.height(),
                        actor.id(),
                        now);
            }
            objectRepository.save(entity);
            changed.add(toView(entity));
        }

        WorkspaceSnapshot workspace = workspaceAccessService.advance(workspaceId);
        OperationResult result = new OperationResult(
                workspaceId,
                workspace.revision(),
                workspace.eventSeq(),
                operationId,
                changed);
        operationRepository.save(new CanvasOperationEntity(
                workspaceId,
                operationId,
                actor.id(),
                requestHash,
                workspace.revision(),
                workspace.eventSeq(),
                "MUTATE",
                writeResult(result),
                now));
        realtimeHub.publishAfterCommit(new RealtimeSignal(RealtimeChannels.workspace(workspaceId), result.eventSeq()));
        return result;
    }

    @Transactional
    public void applyGenerationResult(ImageGenerationCompletedEvent event) {
        if (event.workspaceId() == null) {
            return;
        }
        long workspaceId = event.workspaceId();
        String operationId = "generation-result:" + event.taskId();
        workspaceAccessService.lockForSystemMutation(workspaceId);
        String requestHash = hash(event);
        Optional<CanvasOperationEntity> existing = operationRepository
                .findByWorkspaceIdAndOperationId(workspaceId, operationId);
        if (existing.isPresent()) {
            if (!existing.get().getRequestHash().equals(requestHash)) {
                throw new ConflictException(
                        "OPERATION_ID_CONFLICT",
                        "The operation id was already used with a different request.");
            }
            return;
        }
        CanvasObjectEntity entity = objectRepository
                .findByWorkspaceIdAndObjectId(workspaceId, event.nodeId())
                .orElse(null);
        if (entity == null || entity.isDeleted()) {
            return;
        }
        Instant now = clock.instant();
        entity.bindGenerationResult(event.assetId(), event.ownerUserId(), now);
        objectRepository.save(entity);
        WorkspaceSnapshot workspace = workspaceAccessService.advance(workspaceId);
        OperationResult result = new OperationResult(
                workspaceId,
                workspace.revision(),
                workspace.eventSeq(),
                operationId,
                List.of(toView(entity)));
        operationRepository.save(new CanvasOperationEntity(
                workspaceId,
                operationId,
                event.ownerUserId(),
                requestHash,
                workspace.revision(),
                workspace.eventSeq(),
                "GENERATION_RESULT",
                writeResult(result),
                now));
        realtimeHub.publishAfterCommit(new RealtimeSignal(RealtimeChannels.workspace(workspaceId), result.eventSeq()));
    }

    @Transactional(readOnly = true)
    public ChangeFeed changes(long workspaceId, long afterSeq, int limit, LocalPrincipal actor) {
        if (afterSeq < 0) {
            throw new ValidationException("INVALID_AFTER_SEQ", "afterSeq must not be negative.");
        }
        if (limit < 1 || limit > MAX_CHANGE_LIMIT) {
            throw new ValidationException("INVALID_LIMIT", "Limit must be between 1 and 200.");
        }
        workspaceAccessService.requireReadable(workspaceId, actor);
        List<CanvasOperationEntity> operations = operationRepository
                .findByWorkspaceIdAndEventSeqGreaterThanOrderByEventSeqAsc(
                        workspaceId, afterSeq, PageRequest.of(0, limit + 1));
        boolean hasMore = operations.size() > limit;
        List<OperationResult> items = operations.stream()
                .limit(limit)
                .map(this::readResult)
                .toList();
        long lastEventSeq = items.isEmpty() ? afterSeq : items.getLast().eventSeq();
        return new ChangeFeed(items, lastEventSeq, hasMore);
    }

    private String validateCommand(ApplyOperationCommand command) {
        if (command == null || !StringUtils.hasText(command.operationId())
                || command.operationId().trim().length() > 128) {
            throw new ValidationException("INVALID_OPERATION_ID", "operationId is required and must not exceed 128 characters.");
        }
        if (command.mutations().isEmpty() || command.mutations().size() > MAX_MUTATIONS) {
            throw new ValidationException("INVALID_MUTATIONS", "Between 1 and 50 mutations are required.");
        }
        Set<String> objectIds = new HashSet<>();
        for (CanvasMutation mutation : command.mutations()) {
            if (mutation == null || mutation.action() == null) {
                throw new ValidationException("INVALID_MUTATION", "Mutation action is required.");
            }
            if (!StringUtils.hasText(mutation.objectId()) || mutation.objectId().trim().length() > 128) {
                throw new ValidationException("INVALID_OBJECT_ID", "objectId is required and must not exceed 128 characters.");
            }
            if (!objectIds.add(mutation.objectId().trim())) {
                throw new ValidationException("DUPLICATE_OBJECT_ID", "Each object may appear once per operation.");
            }
            if (mutation.action() == MutationAction.UPSERT) {
                if (!StringUtils.hasText(mutation.objectType()) || mutation.objectType().trim().length() > 32) {
                    throw new ValidationException("INVALID_OBJECT_TYPE", "objectType is required and must not exceed 32 characters.");
                }
                CanvasObjectContent content = mutation.content();
                if (content == null) {
                    throw new ValidationException("INVALID_OBJECT_CONTENT", "Object content is required for UPSERT.");
                }
                if (content.title() != null && content.title().length() > 255) {
                    throw new ValidationException("INVALID_OBJECT_TITLE", "Object title must not exceed 255 characters.");
                }
                validateCoordinate(content.x(), "x");
                validateCoordinate(content.y(), "y");
                validateCoordinate(content.width(), "width");
                validateCoordinate(content.height(), "height");
            }
        }
        return command.operationId().trim();
    }

    private static void validateCoordinate(BigDecimal value, String name) {
        if (value != null && value.abs().compareTo(new BigDecimal("99999999999.999")) > 0) {
            throw new ValidationException("INVALID_OBJECT_COORDINATE", name + " is out of range.");
        }
    }

    private String hash(ApplyOperationCommand command) {
        return sha256(command);
    }

    private String hash(ImageGenerationCompletedEvent event) {
        return sha256(event);
    }

    private String sha256(Object value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(
                    objectMapper.writeValueAsString(value).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException | JacksonException exception) {
            throw new IllegalStateException("Canvas operation hash could not be calculated.", exception);
        }
    }

    private String writeResult(OperationResult result) {
        try {
            return objectMapper.writeValueAsString(result);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Canvas operation result could not be serialized.", exception);
        }
    }

    private OperationResult readResult(CanvasOperationEntity operation) {
        try {
            return objectMapper.readValue(operation.getResultJson(), OperationResult.class);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Canvas operation result could not be deserialized.", exception);
        }
    }

    private static CanvasObjectView toView(CanvasObjectEntity entity) {
        return new CanvasObjectView(
                entity.getObjectId(),
                entity.getObjectType(),
                entity.getTitle(),
                entity.getTextContent(),
                entity.getPrompt(),
                entity.getAssetId(),
                entity.getX(),
                entity.getY(),
                entity.getWidth(),
                entity.getHeight(),
                entity.getVersion(),
                entity.isDeleted());
    }
}
