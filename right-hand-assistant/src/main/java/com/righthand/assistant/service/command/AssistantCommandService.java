package com.righthand.assistant.service.command;

import com.righthand.assistant.entity.command.AssistantCommandEntity;
import com.righthand.assistant.entity.session.AssistantSessionEntity;
import com.righthand.assistant.repository.command.AssistantCommandRepository;
import com.righthand.assistant.service.session.AssistantAccessService;
import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;

@Service
public class AssistantCommandService {
    private static final int MAX_JSON_LENGTH = 100_000;

    private final AssistantAccessService access;
    private final AssistantCommandRepository commandRepository;
    private final Clock clock;

    public AssistantCommandService(
            AssistantAccessService access,
            AssistantCommandRepository commandRepository,
            Clock clock) {
        this.access = access;
        this.commandRepository = commandRepository;
        this.clock = clock;
    }

    @Transactional
    public CommandView create(
            long sessionId, String clientRequestId, String kind, JsonNode payload, LocalPrincipal actor) {
        if (!StringUtils.hasText(kind) || kind.trim().length() > 64) {
            throw new ValidationException(
                    "INVALID_COMMAND_KIND", "Command kind must be between 1 and 64 characters.");
        }
        String normalizedClientRequestId = AssistantAccessService.validateClientRequestId(clientRequestId);
        access.validateJsonSize(payload, "payload", MAX_JSON_LENGTH);
        String payloadJson = access.writeJson(payload);
        AssistantSessionEntity session = access.requireSession(sessionId, actor);
        AssistantCommandEntity existing = commandRepository
                .findByOwnerUserIdAndClientRequestId(session.getOwnerUserId(), normalizedClientRequestId)
                .orElse(null);
        if (existing != null) {
            if (existing.getSessionId() != sessionId
                    || !existing.getKind().equals(kind.trim())
                    || !existing.getPayloadJson().equals(payloadJson)) {
                throw new ConflictException(
                        "ASSISTANT_COMMAND_IDEMPOTENCY_CONFLICT",
                        "The clientRequestId was already used with a different command.");
            }
            return toView(existing);
        }
        AssistantCommandEntity command = commandRepository.save(new AssistantCommandEntity(
                sessionId,
                session.getOwnerUserId(),
                normalizedClientRequestId,
                kind.trim(),
                payloadJson,
                clock.instant()));
        access.recordEvent(
                session,
                null,
                "COMMAND_RECORDED",
                Map.of("commandId", command.getId(), "kind", command.getKind()));
        return toView(command);
    }

    @Transactional(readOnly = true)
    public PageResult<CommandView> list(
            Long sessionId, String status, int page, int size, LocalPrincipal actor) {
        AssistantAccessService.validatePage(page, size);
        String normalizedStatus = StringUtils.hasText(status) ? status.trim() : null;
        Page<AssistantCommandEntity> commands;
        if (sessionId != null) {
            access.requireSession(sessionId, actor);
            if (normalizedStatus != null) {
                commands = commandRepository.findByOwnerUserIdAndSessionIdAndStatusOrderByIdDesc(
                        actor.id(), sessionId, normalizedStatus, PageRequest.of(page, size));
            } else {
                commands = commandRepository.findByOwnerUserIdAndSessionIdOrderByIdDesc(
                        actor.id(), sessionId, PageRequest.of(page, size));
            }
        } else if (normalizedStatus != null) {
            commands = commandRepository.findByOwnerUserIdAndStatusOrderByIdDesc(
                    actor.id(), normalizedStatus, PageRequest.of(page, size));
        } else {
            commands = commandRepository.findByOwnerUserIdOrderByIdDesc(
                    actor.id(), PageRequest.of(page, size));
        }
        return new PageResult<>(
                commands.getContent().stream().map(this::toView).toList(),
                page,
                size,
                commands.getTotalElements());
    }

    @Transactional(readOnly = true)
    public CommandView lookup(long sessionId, String clientRequestId, LocalPrincipal actor) {
        String normalizedClientRequestId = AssistantAccessService.validateClientRequestId(clientRequestId);
        AssistantSessionEntity session = access.requireSession(sessionId, actor);
        AssistantCommandEntity command = commandRepository
                .findByOwnerUserIdAndClientRequestId(session.getOwnerUserId(), normalizedClientRequestId)
                .orElseThrow(() -> new NotFoundException(
                        "ASSISTANT_COMMAND_NOT_FOUND", "Assistant command was not found."));
        if (command.getSessionId() != sessionId) {
            throw new NotFoundException("ASSISTANT_COMMAND_NOT_FOUND", "Assistant command was not found.");
        }
        return toView(command);
    }

    @Transactional(readOnly = true)
    public CommandView get(long commandId, LocalPrincipal actor) {
        AssistantCommandEntity command = commandRepository.findById(commandId)
                .orElseThrow(() -> new NotFoundException(
                        "ASSISTANT_COMMAND_NOT_FOUND", "Assistant command was not found."));
        access.requireSession(command.getSessionId(), actor);
        return toView(command);
    }

    private CommandView toView(AssistantCommandEntity command) {
        return new CommandView(
                command.getId(),
                command.getSessionId(),
                command.getOwnerUserId(),
                command.getClientRequestId(),
                command.getKind(),
                command.getStatus(),
                access.readJson(command.getPayloadJson()),
                access.readJson(command.getResultJson()),
                command.getCreatedAt(),
                command.getUpdatedAt());
    }

    public record CommandView(
            long id,
            long sessionId,
            long ownerUserId,
            String clientRequestId,
            String kind,
            String status,
            JsonNode payload,
            JsonNode result,
            Instant createdAt,
            Instant updatedAt) {
    }
}
