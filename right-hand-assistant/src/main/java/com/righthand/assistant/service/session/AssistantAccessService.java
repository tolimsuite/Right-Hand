package com.righthand.assistant.service.session;

import com.righthand.assistant.entity.session.AssistantSessionEntity;
import com.righthand.assistant.entity.session.AssistantSessionEventEntity;
import com.righthand.assistant.repository.session.AssistantSessionEventRepository;
import com.righthand.assistant.repository.session.AssistantSessionRepository;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.support.crypto.Sha256;
import com.righthand.support.error.ForbiddenException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import com.righthand.support.pagination.PageValidator;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class AssistantAccessService {
    private static final int MAX_CLIENT_REQUEST_ID_LENGTH = 128;

    private final AssistantSessionRepository sessionRepository;
    private final AssistantSessionEventRepository eventRepository;
    private final Clock clock;
    private final ObjectMapper objectMapper;

    public AssistantAccessService(
            AssistantSessionRepository sessionRepository,
            AssistantSessionEventRepository eventRepository,
            Clock clock,
            ObjectMapper objectMapper) {
        this.sessionRepository = sessionRepository;
        this.eventRepository = eventRepository;
        this.clock = clock;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public AssistantSessionEntity requireSession(long sessionId, LocalPrincipal actor) {
        AssistantSessionEntity session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new NotFoundException(
                        "ASSISTANT_SESSION_NOT_FOUND", "Assistant session was not found."));
        requireVisible(session, actor);
        return session;
    }

    @Transactional(readOnly = true)
    public AssistantSessionEntity requireSessionForUpdate(long sessionId, LocalPrincipal actor) {
        AssistantSessionEntity session = sessionRepository.findByIdForUpdate(sessionId)
                .orElseThrow(() -> new NotFoundException(
                        "ASSISTANT_SESSION_NOT_FOUND", "Assistant session was not found."));
        requireVisible(session, actor);
        return session;
    }

    private static void requireVisible(AssistantSessionEntity session, LocalPrincipal actor) {
        if (session.isDeleted()) {
            throw new NotFoundException("ASSISTANT_SESSION_NOT_FOUND", "Assistant session was not found.");
        }
        if (!actor.isMgt() && session.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException(
                    "ASSISTANT_SESSION_ACCESS_DENIED", "You do not have access to this assistant session.");
        }
    }

    public static void validatePage(int page, int size) {
        PageValidator.validate(page, size);
    }

    public static String validateClientRequestId(String clientRequestId) {
        if (!StringUtils.hasText(clientRequestId)
                || clientRequestId.trim().length() > MAX_CLIENT_REQUEST_ID_LENGTH) {
            throw new ValidationException(
                    "INVALID_CLIENT_REQUEST_ID", "clientRequestId must be between 1 and 128 characters.");
        }
        return clientRequestId.trim();
    }

    public static String validateOptionalText(String value, String field, int maxLength) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new ValidationException(
                    "INVALID_" + field.toUpperCase(), field + " must not exceed " + maxLength + " characters.");
        }
        return trimmed.isEmpty() ? null : trimmed;
    }

    public String writeJson(JsonNode node) {
        if (node == null) {
            return "{}";
        }
        try {
            return objectMapper.writeValueAsString(node);
        } catch (JacksonException exception) {
            throw new ValidationException("INVALID_JSON_PAYLOAD", "The JSON payload could not be serialized.");
        }
    }

    public String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new ValidationException("INVALID_JSON_PAYLOAD", "The JSON payload could not be serialized.");
        }
    }

    public JsonNode readJson(String json) {
        if (json == null) {
            return null;
        }
        try {
            return objectMapper.readTree(json);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Stored assistant JSON could not be read.", exception);
        }
    }

    public void validateJsonSize(JsonNode node, String field, int maxLength) {
        if (node == null) {
            return;
        }
        String serialized = writeJson(node);
        if (serialized.length() > maxLength) {
            throw new ValidationException(
                    "INVALID_JSON_PAYLOAD",
                    field + " must not exceed " + maxLength + " characters.");
        }
    }

    @Transactional
    public AssistantSessionEventEntity recordEvent(
            AssistantSessionEntity session, Long runId, String eventType, Object payload) {
        Instant now = clock.instant();
        String payloadJson = payload == null ? "{}" : writeJson(payload);
        return eventRepository.save(new AssistantSessionEventEntity(
                session.getId(),
                session.getOwnerUserId(),
                runId,
                eventType,
                payloadJson,
                now));
    }

    public static String sha256Hex(String value) {
        return Sha256.hex(value);
    }
}
