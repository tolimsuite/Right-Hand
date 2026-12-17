package com.righthand.assistant.service.governance;

import com.righthand.assistant.entity.run.AssistantApprovalEntity;
import com.righthand.assistant.entity.session.AssistantSessionEntity;
import com.righthand.assistant.repository.run.AssistantApprovalRepository;
import com.righthand.assistant.repository.run.AssistantRunRepository;
import com.righthand.assistant.service.session.AssistantAccessService;
import com.righthand.assistant.tool.AgentTool;
import com.righthand.assistant.tool.AgentToolRegistry;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.model.service.model.ModelCatalogService;
import com.righthand.model.service.model.TextModelSpec;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

@Service
public class AssistantGovernanceService {
    private static final String KIND_PLAN = "PLAN";
    private static final String KIND_OPERATION = "OPERATION";
    private static final String STATUS_QUOTED = "QUOTED";
    private static final String STATUS_CONFIRMED = "CONFIRMED";
    private static final String STATUS_APPROVED = "APPROVED";
    private static final String STATUS_EXPIRED = "EXPIRED";
    private static final String STATUS_REJECTED = "REJECTED";
    private static final BigDecimal OPERATION_QUOTE_COST = new BigDecimal("0.0100");
    private static final int DEFAULT_EXPIRY_SECONDS = 3600;
    private static final int MIN_EXPIRY_SECONDS = 60;
    private static final int MAX_EXPIRY_SECONDS = 86_400;
    private static final int MAX_CONTENT_LENGTH = 100_000;
    private static final int MAX_JSON_LENGTH = 100_000;

    private final AssistantAccessService access;
    private final AssistantApprovalRepository approvalRepository;
    private final AssistantRunRepository runRepository;
    private final ModelCatalogService modelCatalogService;
    private final AgentToolRegistry toolRegistry;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public AssistantGovernanceService(
            AssistantAccessService access,
            AssistantApprovalRepository approvalRepository,
            AssistantRunRepository runRepository,
            ModelCatalogService modelCatalogService,
            AgentToolRegistry toolRegistry,
            ObjectMapper objectMapper,
            Clock clock) {
        this.access = access;
        this.approvalRepository = approvalRepository;
        this.runRepository = runRepository;
        this.modelCatalogService = modelCatalogService;
        this.toolRegistry = toolRegistry;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional
    public ApprovalView quotePlanning(
            long sessionId,
            String modelCode,
            String content,
            String clientRequestId,
            Integer expiresInSeconds,
            LocalPrincipal actor) {
        String normalizedModelCode = requireTrimmed(modelCode, "modelCode", 128, "INVALID_MODEL_CODE");
        if (!StringUtils.hasText(content) || content.length() > MAX_CONTENT_LENGTH) {
            throw new ValidationException(
                    "INVALID_MESSAGE_CONTENT", "Message content must be between 1 and 100000 characters.");
        }
        String normalizedClientRequestId = AssistantAccessService.validateClientRequestId(clientRequestId);
        long expirySeconds = validateExpiry(expiresInSeconds);
        AssistantSessionEntity session = access.requireSession(sessionId, actor);
        ObjectNode inputNode = objectMapper.createObjectNode();
        inputNode.put("content", content);
        String inputJson = access.writeJson(inputNode);
        AssistantApprovalEntity existing = approvalRepository
                .findByOwnerUserIdAndClientRequestId(session.getOwnerUserId(), normalizedClientRequestId)
                .orElse(null);
        if (existing != null) {
            if (!KIND_PLAN.equals(existing.getKind())
                    || existing.getSessionId() != sessionId
                    || !existing.getSubject().equals(normalizedModelCode)
                    || !existing.getInputJson().equals(inputJson)) {
                throw new ConflictException(
                        "ASSISTANT_APPROVAL_IDEMPOTENCY_CONFLICT",
                        "The clientRequestId was already used with a different planning request.");
            }
            return toView(existing);
        }
        TextModelSpec model = modelCatalogService.requireTextModel(normalizedModelCode);
        Instant now = clock.instant();
        long estimatedTokens = Math.max(1L, (content.codePointCount(0, content.length()) + 3L) / 4L);
        BigDecimal estimatedCost = model.unitCost().setScale(4, RoundingMode.HALF_UP);
        ObjectNode quoteNode = objectMapper.createObjectNode();
        quoteNode.put("modelCode", model.modelCode());
        quoteNode.put("estimatedTokens", estimatedTokens);
        quoteNode.put("estimatedCost", estimatedCost.toPlainString());
        quoteNode.put("contentChars", content.length());
        quoteNode.put("currency", "CREDIT");
        AssistantApprovalEntity approval = approvalRepository.save(new AssistantApprovalEntity(
                KIND_PLAN,
                sessionId,
                session.getOwnerUserId(),
                null,
                normalizedModelCode,
                inputJson,
                access.writeJson(quoteNode),
                estimatedCost,
                normalizedClientRequestId,
                now.plusSeconds(expirySeconds),
                now));
        recordQuoteEvent(session, approval, "PLANNING_QUOTED");
        return toView(approval);
    }

    @Transactional(readOnly = true)
    public ApprovalView getPlanningQuote(long quoteId, LocalPrincipal actor) {
        AssistantApprovalEntity approval = requireApproval(quoteId);
        requireKind(approval, KIND_PLAN, "ASSISTANT_PLAN_QUOTE_NOT_FOUND", "Planning quote was not found.");
        access.requireSession(approval.getSessionId(), actor);
        return toView(approval);
    }

    @Transactional
    public ApprovalView confirmPlanningQuote(long quoteId, LocalPrincipal actor) {
        AssistantApprovalEntity approval = requireApprovalForUpdate(quoteId);
        requireKind(approval, KIND_PLAN, "ASSISTANT_PLAN_QUOTE_NOT_FOUND", "Planning quote was not found.");
        AssistantSessionEntity session = access.requireSession(approval.getSessionId(), actor);
        Instant now = clock.instant();
        if (!STATUS_QUOTED.equals(approval.getStatus())) {
            throw new ConflictException(
                    "ASSISTANT_PLAN_QUOTE_NOT_CONFIRMABLE",
                    "Only a quoted plan can be confirmed.");
        }
        if (approval.getExpiresAt() != null && !now.isBefore(approval.getExpiresAt())) {
            approval.markExpired(now);
            approvalRepository.save(approval);
            throw new ConflictException("ASSISTANT_PLAN_QUOTE_EXPIRED", "The planning quote has expired.");
        }
        approval.markDecided(STATUS_CONFIRMED, actor.id(), now);
        approvalRepository.save(approval);
        access.recordEvent(
                session,
                null,
                "PLAN_CONFIRMED",
                Map.of("approvalId", quoteId, "subject", approval.getSubject()));
        return toView(approval);
    }

    @Transactional
    public ApprovalView quoteOperation(
            long sessionId,
            String toolName,
            JsonNode arguments,
            Long runId,
            String clientRequestId,
            Integer expiresInSeconds,
            LocalPrincipal actor) {
        String normalizedToolName = requireTrimmed(toolName, "toolName", 64, "INVALID_TOOL_NAME");
        AgentTool tool = toolRegistry.find(normalizedToolName)
                .orElseThrow(() -> new ValidationException(
                        "UNKNOWN_ASSISTANT_TOOL", "Assistant tool was not found."));
        JsonNode normalizedArguments = arguments == null ? objectMapper.createObjectNode() : arguments;
        access.validateJsonSize(normalizedArguments, "arguments", MAX_JSON_LENGTH);
        String normalizedClientRequestId = AssistantAccessService.validateClientRequestId(clientRequestId);
        long expirySeconds = validateExpiry(expiresInSeconds);
        AssistantSessionEntity session = access.requireSession(sessionId, actor);
        if (runId != null) {
            runRepository.findByIdAndSessionId(runId, sessionId)
                    .orElseThrow(() -> new NotFoundException(
                            "ASSISTANT_RUN_NOT_FOUND", "Assistant run was not found."));
        }
        ObjectNode inputNode = objectMapper.createObjectNode();
        inputNode.set("arguments", normalizedArguments);
        if (runId != null) {
            inputNode.put("runId", runId);
        }
        String inputJson = access.writeJson(inputNode);
        AssistantApprovalEntity existing = approvalRepository
                .findByOwnerUserIdAndClientRequestId(session.getOwnerUserId(), normalizedClientRequestId)
                .orElse(null);
        if (existing != null) {
            if (!KIND_OPERATION.equals(existing.getKind())
                    || existing.getSessionId() != sessionId
                    || !existing.getSubject().equals(normalizedToolName)
                    || !existing.getInputJson().equals(inputJson)) {
                throw new ConflictException(
                        "ASSISTANT_APPROVAL_IDEMPOTENCY_CONFLICT",
                        "The clientRequestId was already used with a different operation request.");
            }
            return toView(existing);
        }
        Instant now = clock.instant();
        ObjectNode quoteNode = objectMapper.createObjectNode();
        quoteNode.put("toolName", normalizedToolName);
        quoteNode.put("requiresApproval", tool.requiresApproval());
        quoteNode.put("estimatedCost", OPERATION_QUOTE_COST.toPlainString());
        quoteNode.put("currency", "CREDIT");
        quoteNode.put("description", tool.description());
        AssistantApprovalEntity approval = approvalRepository.save(new AssistantApprovalEntity(
                KIND_OPERATION,
                sessionId,
                session.getOwnerUserId(),
                runId,
                normalizedToolName,
                inputJson,
                access.writeJson(quoteNode),
                OPERATION_QUOTE_COST,
                normalizedClientRequestId,
                now.plusSeconds(expirySeconds),
                now));
        recordQuoteEvent(session, approval, "OPERATION_QUOTED");
        return toView(approval);
    }

    @Transactional(readOnly = true)
    public ApprovalView getApproval(long approvalId, LocalPrincipal actor) {
        AssistantApprovalEntity approval = requireApproval(approvalId);
        access.requireSession(approval.getSessionId(), actor);
        return toView(approval);
    }

    @Transactional
    public ApprovalView approveOperation(long approvalId, LocalPrincipal actor) {
        AssistantApprovalEntity approval = requireApprovalForUpdate(approvalId);
        requireKind(approval, KIND_OPERATION, "ASSISTANT_OPERATION_QUOTE_NOT_FOUND",
                "Operation quote was not found.");
        AssistantSessionEntity session = access.requireSession(approval.getSessionId(), actor);
        Instant now = clock.instant();
        if (!STATUS_QUOTED.equals(approval.getStatus())) {
            throw new ConflictException(
                    "ASSISTANT_OPERATION_NOT_QUOTED", "Only a quoted operation can be approved.");
        }
        if (approval.getExpiresAt() != null && !now.isBefore(approval.getExpiresAt())) {
            approval.markExpired(now);
            approvalRepository.save(approval);
            throw new ConflictException("ASSISTANT_OPERATION_QUOTE_EXPIRED", "The operation quote has expired.");
        }
        approval.markDecided(STATUS_APPROVED, actor.id(), now);
        approvalRepository.save(approval);
        access.recordEvent(
                session,
                approval.getRunId(),
                "OPERATION_APPROVED",
                Map.of("approvalId", approvalId, "toolName", approval.getSubject()));
        return toView(approval);
    }

    @Transactional
    public ApprovalView rejectOperation(long approvalId, LocalPrincipal actor) {
        AssistantApprovalEntity approval = requireApprovalForUpdate(approvalId);
        requireKind(approval, KIND_OPERATION, "ASSISTANT_OPERATION_QUOTE_NOT_FOUND",
                "Operation quote was not found.");
        AssistantSessionEntity session = access.requireSession(approval.getSessionId(), actor);
        if (!STATUS_QUOTED.equals(approval.getStatus())) {
            throw new ConflictException(
                    "ASSISTANT_OPERATION_NOT_QUOTED", "Only a quoted operation can be rejected.");
        }
        Instant now = clock.instant();
        approval.markDecided(STATUS_REJECTED, actor.id(), now);
        approvalRepository.save(approval);
        access.recordEvent(
                session,
                approval.getRunId(),
                "OPERATION_REJECTED",
                Map.of("approvalId", approvalId, "toolName", approval.getSubject()));
        return toView(approval);
    }

    @Transactional
    public ApprovalView resolveEffect(long approvalId, String outcome, JsonNode detail, LocalPrincipal actor) {
        if (!StringUtils.hasText(outcome) || outcome.trim().length() > 24) {
            throw new ValidationException("INVALID_EFFECT_OUTCOME", "outcome must be between 1 and 24 characters.");
        }
        String normalizedOutcome = outcome.trim().toUpperCase(java.util.Locale.ROOT);
        access.validateJsonSize(detail, "detail", MAX_JSON_LENGTH);
        AssistantApprovalEntity approval = requireApprovalForUpdate(approvalId);
        requireKind(approval, KIND_OPERATION, "ASSISTANT_OPERATION_QUOTE_NOT_FOUND",
                "Operation quote was not found.");
        AssistantSessionEntity session = access.requireSession(approval.getSessionId(), actor);
        Instant now = clock.instant();
        if (!STATUS_APPROVED.equals(approval.getStatus())) {
            throw new ConflictException(
                    "ASSISTANT_OPERATION_NOT_APPROVED", "The operation must be approved before its effect is resolved.");
        }
        if (approval.getEffectStatus() != null) {
            throw new ConflictException(
                    "ASSISTANT_EFFECT_ALREADY_RESOLVED", "The operation effect has already been resolved.");
        }
        approval.markEffectResolved(normalizedOutcome, access.writeJson(detail), now);
        approvalRepository.save(approval);
        access.recordEvent(
                session,
                approval.getRunId(),
                "EFFECT_RESOLVED",
                Map.of("approvalId", approvalId, "effectStatus", normalizedOutcome));
        return toView(approval);
    }

    private AssistantApprovalEntity requireApproval(long approvalId) {
        return approvalRepository.findById(approvalId)
                .orElseThrow(() -> new NotFoundException(
                        "ASSISTANT_APPROVAL_NOT_FOUND", "Assistant approval was not found."));
    }

    private AssistantApprovalEntity requireApprovalForUpdate(long approvalId) {
        return approvalRepository.findByIdForUpdate(approvalId)
                .orElseThrow(() -> new NotFoundException(
                        "ASSISTANT_APPROVAL_NOT_FOUND", "Assistant approval was not found."));
    }

    private static void requireKind(
            AssistantApprovalEntity approval, String kind, String code, String message) {
        if (!kind.equals(approval.getKind())) {
            throw new NotFoundException(code, message);
        }
    }

    private void recordQuoteEvent(
            AssistantSessionEntity session, AssistantApprovalEntity approval, String eventType) {
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("approvalId", approval.getId());
        payload.put("kind", approval.getKind());
        payload.put("subject", approval.getSubject());
        payload.put("quotedCost", approval.getQuotedCost().toPlainString());
        access.recordEvent(session, approval.getRunId(), eventType, payload);
    }

    private static long validateExpiry(Integer expiresInSeconds) {
        long value = expiresInSeconds == null ? DEFAULT_EXPIRY_SECONDS : expiresInSeconds;
        if (value < MIN_EXPIRY_SECONDS || value > MAX_EXPIRY_SECONDS) {
            throw new ValidationException(
                    "INVALID_QUOTE_EXPIRY", "expiresInSeconds must be between 60 and 86400.");
        }
        return value;
    }

    private static String requireTrimmed(String value, String field, int maxLength, String code) {
        if (!StringUtils.hasText(value)) {
            throw new ValidationException(code, field + " is required.");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new ValidationException(code, field + " must not exceed " + maxLength + " characters.");
        }
        return trimmed;
    }

    private ApprovalView toView(AssistantApprovalEntity approval) {
        return new ApprovalView(
                approval.getId(),
                approval.getSessionId(),
                approval.getOwnerUserId(),
                approval.getRunId(),
                approval.getKind(),
                approval.getSubject(),
                access.readJson(approval.getInputJson()),
                access.readJson(approval.getQuoteJson()),
                approval.getQuotedCost(),
                approval.getStatus(),
                approval.getRevision(),
                approval.getClientRequestId(),
                approval.getExpiresAt(),
                approval.getDecidedByUserId(),
                approval.getDecidedAt(),
                approval.getEffectStatus(),
                access.readJson(approval.getEffectJson()),
                approval.getCreatedAt(),
                approval.getUpdatedAt());
    }

    public record ApprovalView(
            long id,
            long sessionId,
            long ownerUserId,
            Long runId,
            String kind,
            String subject,
            JsonNode input,
            JsonNode quote,
            BigDecimal quotedCost,
            String status,
            long revision,
            String clientRequestId,
            Instant expiresAt,
            Long decidedByUserId,
            Instant decidedAt,
            String effectStatus,
            JsonNode effect,
            Instant createdAt,
            Instant updatedAt) {
    }
}
