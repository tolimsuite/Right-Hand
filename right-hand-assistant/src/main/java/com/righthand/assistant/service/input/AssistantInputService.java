package com.righthand.assistant.service.input;

import com.righthand.assistant.entity.input.AssistantInputRequestEntity;
import com.righthand.assistant.entity.run.AssistantRunEntity;
import com.righthand.assistant.entity.session.AssistantSessionEntity;
import com.righthand.assistant.repository.input.AssistantInputRequestRepository;
import com.righthand.assistant.repository.run.AssistantRunRepository;
import com.righthand.assistant.service.session.AssistantAccessService;
import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;

@Service
public class AssistantInputService {
    private static final List<String> TERMINAL_RUN_STATUSES = List.of("SUCCEEDED", "FAILED", "CANCELLED");
    private static final int MAX_JSON_LENGTH = 200_000;

    private final AssistantAccessService access;
    private final AssistantInputRequestRepository inputRepository;
    private final AssistantRunRepository runRepository;
    private final Clock clock;

    public AssistantInputService(
            AssistantAccessService access,
            AssistantInputRequestRepository inputRepository,
            AssistantRunRepository runRepository,
            Clock clock) {
        this.access = access;
        this.inputRepository = inputRepository;
        this.runRepository = runRepository;
        this.clock = clock;
    }

    @Transactional
    public InputRequestView create(long sessionId, String prompt, Long runId, LocalPrincipal actor) {
        if (!StringUtils.hasText(prompt) || prompt.trim().length() > 2000) {
            throw new ValidationException(
                    "INVALID_INPUT_PROMPT", "Input prompt must be between 1 and 2000 characters.");
        }
        AssistantSessionEntity session = access.requireSession(sessionId, actor);
        AssistantRunEntity run = null;
        if (runId != null) {
            run = runRepository.findByIdAndSessionId(runId, sessionId)
                    .orElseThrow(() -> new NotFoundException(
                            "ASSISTANT_RUN_NOT_FOUND", "Assistant run was not found."));
            if (TERMINAL_RUN_STATUSES.contains(run.getStatus())) {
                throw new ConflictException(
                        "ASSISTANT_RUN_NOT_ACTIVE", "The assistant run is no longer active.");
            }
        }
        Instant now = clock.instant();
        AssistantInputRequestEntity input =
                inputRepository.save(new AssistantInputRequestEntity(
                        sessionId, session.getOwnerUserId(), runId, prompt.trim(), now));
        if (run != null) {
            run.markWaitingInput(now);
            runRepository.save(run);
        }
        access.recordEvent(
                session,
                runId,
                "INPUT_REQUESTED",
                Map.of("inputRequestId", input.getId(), "status", input.getStatus()));
        return toView(input);
    }

    @Transactional
    public InputRequestView saveDraft(long inputId, JsonNode draft, LocalPrincipal actor) {
        AssistantInputRequestEntity input = requireForUpdate(inputId);
        AssistantSessionEntity session = access.requireSession(input.getSessionId(), actor);
        requireEditable(input);
        access.validateJsonSize(draft, "draft", MAX_JSON_LENGTH);
        Instant now = clock.instant();
        input.saveDraft(access.writeJson(draft), now);
        inputRepository.save(input);
        access.recordEvent(
                session,
                input.getRunId(),
                "INPUT_DRAFT_SAVED",
                Map.of("inputRequestId", input.getId(), "revision", input.getRevision()));
        return toView(input);
    }

    @Transactional
    public InputRequestView saveView(long inputId, JsonNode view, LocalPrincipal actor) {
        AssistantInputRequestEntity input = requireForUpdate(inputId);
        AssistantSessionEntity session = access.requireSession(input.getSessionId(), actor);
        requireEditable(input);
        access.validateJsonSize(view, "view", MAX_JSON_LENGTH);
        Instant now = clock.instant();
        input.saveView(access.writeJson(view), now);
        inputRepository.save(input);
        access.recordEvent(
                session,
                input.getRunId(),
                "INPUT_VIEW_SAVED",
                Map.of("inputRequestId", input.getId(), "revision", input.getRevision()));
        return toView(input);
    }

    @Transactional
    public InputRequestView submit(long inputId, JsonNode submitted, LocalPrincipal actor) {
        AssistantInputRequestEntity input = requireForUpdate(inputId);
        AssistantSessionEntity session = access.requireSession(input.getSessionId(), actor);
        if ("SUBMITTED".equals(input.getStatus())) {
            throw new ConflictException(
                    "ASSISTANT_INPUT_ALREADY_SUBMITTED", "This input request has already been submitted.");
        }
        if ("CANCELLED".equals(input.getStatus())) {
            throw new ConflictException(
                    "ASSISTANT_INPUT_CANCELLED", "This input request has been cancelled.");
        }
        access.validateJsonSize(submitted, "submitted", MAX_JSON_LENGTH);
        Instant now = clock.instant();
        input.submit(access.writeJson(submitted), now);
        inputRepository.save(input);
        if (input.getRunId() != null) {
            AssistantRunEntity run = runRepository.findByIdForUpdate(input.getRunId()).orElse(null);
            if (run != null && "WAITING_INPUT".equals(run.getStatus())) {
                run.markRunning(now);
                runRepository.save(run);
            }
        }
        access.recordEvent(
                session,
                input.getRunId(),
                "INPUT_SUBMITTED",
                Map.of("inputRequestId", input.getId(), "revision", input.getRevision()));
        return toView(input);
    }

    @Transactional
    public InputRequestView suspend(long inputId, String reason, LocalPrincipal actor) {
        AssistantInputRequestEntity input = requireForUpdate(inputId);
        AssistantSessionEntity session = access.requireSession(input.getSessionId(), actor);
        if (!"OPEN".equals(input.getStatus())) {
            throw new ConflictException(
                    "ASSISTANT_INPUT_NOT_OPEN", "Only an open input request can be suspended.");
        }
        String normalizedReason = reason == null ? null : reason.trim();
        if (normalizedReason != null && normalizedReason.length() > 500) {
            throw new ValidationException(
                    "INVALID_SUSPEND_REASON", "Suspend reason must not exceed 500 characters.");
        }
        Instant now = clock.instant();
        input.suspend(normalizedReason, now);
        inputRepository.save(input);
        if (input.getRunId() != null) {
            AssistantRunEntity run = runRepository.findByIdForUpdate(input.getRunId()).orElse(null);
            if (run != null && !TERMINAL_RUN_STATUSES.contains(run.getStatus())) {
                run.markWaitingInput(now);
                runRepository.save(run);
            }
        }
        access.recordEvent(
                session,
                input.getRunId(),
                "INPUT_SUSPENDED",
                Map.of("inputRequestId", input.getId(), "revision", input.getRevision()));
        return toView(input);
    }

    @Transactional(readOnly = true)
    public InputRequestView get(long inputId, LocalPrincipal actor) {
        AssistantInputRequestEntity input = require(inputId);
        access.requireSession(input.getSessionId(), actor);
        return toView(input);
    }

    @Transactional(readOnly = true)
    public InputRequestView getForMgt(long inputId) {
        return toView(require(inputId));
    }

    @Transactional(readOnly = true)
    public PageResult<InputRequestView> listBySession(
            long sessionId, String status, int page, int size, LocalPrincipal actor) {
        access.requireSession(sessionId, actor);
        AssistantAccessService.validatePage(page, size);
        Page<AssistantInputRequestEntity> inputs;
        if (StringUtils.hasText(status)) {
            inputs = inputRepository.findBySessionIdAndStatusOrderByIdDesc(
                    sessionId, status.trim(), PageRequest.of(page, size));
        } else {
            inputs = inputRepository.findBySessionIdOrderByIdDesc(sessionId, PageRequest.of(page, size));
        }
        return new PageResult<>(
                inputs.getContent().stream().map(this::toView).toList(),
                page,
                size,
                inputs.getTotalElements());
    }

    @Transactional(readOnly = true)
    public PageResult<InputRequestView> listAll(
            String status, Long runId, Long ownerUserId, int page, int size) {
        AssistantAccessService.validatePage(page, size);
        String normalizedStatus = StringUtils.hasText(status) ? status.trim() : null;
        Page<AssistantInputRequestEntity> inputs =
                inputRepository.search(normalizedStatus, runId, ownerUserId, PageRequest.of(page, size));
        return new PageResult<>(
                inputs.getContent().stream().map(this::toView).toList(),
                page,
                size,
                inputs.getTotalElements());
    }

    private AssistantInputRequestEntity require(long inputId) {
        return inputRepository.findById(inputId)
                .orElseThrow(() -> new NotFoundException(
                        "ASSISTANT_INPUT_REQUEST_NOT_FOUND", "Assistant input request was not found."));
    }

    private AssistantInputRequestEntity requireForUpdate(long inputId) {
        return inputRepository.findByIdForUpdate(inputId)
                .orElseThrow(() -> new NotFoundException(
                        "ASSISTANT_INPUT_REQUEST_NOT_FOUND", "Assistant input request was not found."));
    }

    private static void requireEditable(AssistantInputRequestEntity input) {
        if ("SUBMITTED".equals(input.getStatus())) {
            throw new ConflictException(
                    "ASSISTANT_INPUT_ALREADY_SUBMITTED", "This input request has already been submitted.");
        }
    }

    private InputRequestView toView(AssistantInputRequestEntity input) {
        return new InputRequestView(
                input.getId(),
                input.getSessionId(),
                input.getRunId(),
                input.getOwnerUserId(),
                input.getPrompt(),
                input.getStatus(),
                input.getRevision(),
                access.readJson(input.getDraftJson()),
                access.readJson(input.getViewJson()),
                access.readJson(input.getSubmittedJson()),
                input.getSuspendedReason(),
                input.getSubmittedAt(),
                input.getCreatedAt(),
                input.getUpdatedAt());
    }

    public record InputRequestView(
            long id,
            long sessionId,
            Long runId,
            long ownerUserId,
            String prompt,
            String status,
            long revision,
            JsonNode draft,
            JsonNode view,
            JsonNode submitted,
            String suspendedReason,
            Instant submittedAt,
            Instant createdAt,
            Instant updatedAt) {
    }
}
