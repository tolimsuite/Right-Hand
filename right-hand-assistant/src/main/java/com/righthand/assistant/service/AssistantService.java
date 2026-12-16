package com.righthand.assistant.service;

import com.righthand.assistant.infrastructure.persistence.AssistantMessageEntity;
import com.righthand.assistant.infrastructure.persistence.AssistantMessageRepository;
import com.righthand.assistant.infrastructure.persistence.AssistantSessionEntity;
import com.righthand.assistant.infrastructure.persistence.AssistantSessionRepository;
import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.ForbiddenException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class AssistantService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_MESSAGE_LIMIT = 200;
    private static final int MAX_TITLE_LENGTH = 200;
    private static final int MAX_CONTENT_LENGTH = 100_000;
    private static final int MAX_CLIENT_REQUEST_ID_LENGTH = 128;
    private static final String USER_ROLE = "USER";

    private final AssistantSessionRepository sessionRepository;
    private final AssistantMessageRepository messageRepository;
    private final Clock clock;

    public AssistantService(
            AssistantSessionRepository sessionRepository,
            AssistantMessageRepository messageRepository,
            Clock clock) {
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.clock = clock;
    }

    @Transactional
    public AssistantSessionView createSession(String title, LocalPrincipal actor) {
        String normalizedTitle = validateTitle(title);
        Instant now = clock.instant();
        AssistantSessionEntity session = sessionRepository.save(
                new AssistantSessionEntity(actor.id(), normalizedTitle, now));
        return toSessionView(session);
    }

    @Transactional(readOnly = true)
    public PageResult<AssistantSessionView> listSessions(LocalPrincipal actor, int page, int size) {
        validatePage(page, size);
        Page<AssistantSessionEntity> result =
                sessionRepository.findByOwnerUserIdAndDeletedAtIsNullOrderByUpdatedAtDescIdDesc(
                        actor.id(), PageRequest.of(page, size));
        List<AssistantSessionView> items = result.getContent().stream()
                .map(AssistantService::toSessionView)
                .toList();
        return new PageResult<>(items, page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public AssistantSessionView getSession(long sessionId, LocalPrincipal actor) {
        return toSessionView(requireReadableSession(sessionId, actor));
    }

    @Transactional
    public AssistantMessageView appendUserMessage(
            long sessionId, String content, String clientRequestId, LocalPrincipal actor) {
        String normalizedContent = validateContent(content);
        String normalizedClientRequestId = validateClientRequestId(clientRequestId);
        AssistantSessionEntity session = sessionRepository.findByIdForUpdate(sessionId)
                .orElseThrow(() -> new NotFoundException(
                        "ASSISTANT_SESSION_NOT_FOUND", "Assistant session was not found."));
        assertCanAccess(session, actor);
        if (session.isDeleted()) {
            throw new NotFoundException(
                    "ASSISTANT_SESSION_NOT_FOUND", "Assistant session was not found.");
        }
        long ownerUserId = session.getOwnerUserId();
        Optional<AssistantMessageEntity> existing = messageRepository
                .findByOwnerUserIdAndClientRequestId(ownerUserId, normalizedClientRequestId);
        if (existing.isPresent()) {
            AssistantMessageEntity message = existing.get();
            if (message.getSessionId() != sessionId || !message.getContent().equals(normalizedContent)) {
                throw new ConflictException(
                        "ASSISTANT_MESSAGE_IDEMPOTENCY_CONFLICT",
                        "The clientRequestId was already used with different message content.");
            }
            return toMessageView(message);
        }
        long nextSeq = messageRepository.findMaxSeq(sessionId) + 1L;
        Instant now = clock.instant();
        AssistantMessageEntity message = messageRepository.save(new AssistantMessageEntity(
                sessionId, ownerUserId, nextSeq, USER_ROLE, normalizedContent, normalizedClientRequestId, now));
        session.touch(now);
        return toMessageView(message);
    }

    @Transactional(readOnly = true)
    public AssistantMessageFeed listMessages(long sessionId, long afterSeq, int limit, LocalPrincipal actor) {
        requireReadableSession(sessionId, actor);
        if (afterSeq < 0) {
            throw new ValidationException("INVALID_AFTER_SEQ", "afterSeq must not be negative.");
        }
        if (limit < 1 || limit > MAX_MESSAGE_LIMIT) {
            throw new ValidationException("INVALID_LIMIT", "Limit must be between 1 and 200.");
        }
        List<AssistantMessageEntity> messages = messageRepository
                .findBySessionIdAndSeqGreaterThanOrderBySeqAsc(sessionId, afterSeq, PageRequest.of(0, limit + 1));
        boolean hasMore = messages.size() > limit;
        List<AssistantMessageView> items = messages.stream()
                .limit(limit)
                .map(AssistantService::toMessageView)
                .toList();
        long lastSeq = items.isEmpty() ? afterSeq : items.getLast().seq();
        return new AssistantMessageFeed(items, lastSeq, hasMore);
    }

    private AssistantSessionEntity requireReadableSession(long sessionId, LocalPrincipal actor) {
        AssistantSessionEntity session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new NotFoundException(
                        "ASSISTANT_SESSION_NOT_FOUND", "Assistant session was not found."));
        if (session.isDeleted()) {
            throw new NotFoundException(
                    "ASSISTANT_SESSION_NOT_FOUND", "Assistant session was not found.");
        }
        assertCanAccess(session, actor);
        return session;
    }

    private static void assertCanAccess(AssistantSessionEntity session, LocalPrincipal actor) {
        if (!actor.isAdmin() && session.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException(
                    "ASSISTANT_SESSION_ACCESS_DENIED", "You do not have access to this assistant session.");
        }
    }

    private static String validateTitle(String title) {
        if (!StringUtils.hasText(title) || title.trim().length() > MAX_TITLE_LENGTH) {
            throw new ValidationException(
                    "INVALID_SESSION_TITLE", "Session title must be between 1 and 200 characters.");
        }
        return title.trim();
    }

    private static String validateContent(String content) {
        if (!StringUtils.hasText(content) || content.length() > MAX_CONTENT_LENGTH) {
            throw new ValidationException(
                    "INVALID_MESSAGE_CONTENT", "Message content must be between 1 and 100000 characters.");
        }
        return content;
    }

    private static String validateClientRequestId(String clientRequestId) {
        if (!StringUtils.hasText(clientRequestId)
                || clientRequestId.trim().length() > MAX_CLIENT_REQUEST_ID_LENGTH) {
            throw new ValidationException(
                    "INVALID_CLIENT_REQUEST_ID", "clientRequestId must be between 1 and 128 characters.");
        }
        return clientRequestId.trim();
    }

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException("INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
    }

    private static AssistantSessionView toSessionView(AssistantSessionEntity session) {
        return new AssistantSessionView(
                session.getId(),
                session.getOwnerUserId(),
                session.getTitle(),
                session.getCreatedAt(),
                session.getUpdatedAt());
    }

    static AssistantMessageView toMessageView(AssistantMessageEntity message) {
        return new AssistantMessageView(
                message.getId(),
                message.getSessionId(),
                message.getOwnerUserId(),
                message.getSeq(),
                message.getRole(),
                message.getContent(),
                message.getClientRequestId(),
                message.getCreatedAt());
    }
}
