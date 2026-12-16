package com.righthand.realtime.service;

import com.righthand.communal.page.PageResult;
import com.righthand.realtime.RealtimeChannels;
import com.righthand.realtime.RealtimeHub;
import com.righthand.realtime.RealtimeSignal;
import com.righthand.realtime.infrastructure.persistence.UserEventEntity;
import com.righthand.realtime.infrastructure.persistence.UserEventRepository;
import com.righthand.realtime.infrastructure.persistence.UserEventStreamEntity;
import com.righthand.realtime.infrastructure.persistence.UserEventStreamRepository;
import com.righthand.support.error.ForbiddenException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class UserEventService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_EVENT_TYPE_LENGTH = 64;
    private static final int MAX_PAYLOAD_LENGTH = 65_536;

    private final UserEventRepository eventRepository;
    private final UserEventStreamRepository streamRepository;
    private final RealtimeHub realtimeHub;
    private final Clock clock;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate requiresNewTransaction;

    public UserEventService(
            UserEventRepository eventRepository,
            UserEventStreamRepository streamRepository,
            RealtimeHub realtimeHub,
            Clock clock,
            ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager) {
        this.eventRepository = eventRepository;
        this.streamRepository = streamRepository;
        this.realtimeHub = realtimeHub;
        this.clock = clock;
        this.objectMapper = objectMapper;
        this.requiresNewTransaction = new TransactionTemplate(transactionManager);
        this.requiresNewTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Transactional
    public UserEventView append(long userId, String eventType, String payloadJson) {
        if (userId < 1) {
            throw new ValidationException(
                    "INVALID_USER_EVENT_RECIPIENT", "User event recipient is required.");
        }
        String normalizedType = requireEventType(eventType);
        validatePayload(payloadJson);
        ensureStreamRow(userId);
        UserEventStreamEntity stream = streamRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new IllegalStateException(
                        "User event stream is missing: userId=" + userId));
        long seq = stream.allocateSeq();
        UserEventEntity event = eventRepository.saveAndFlush(
                new UserEventEntity(userId, seq, normalizedType, payloadJson, clock.instant()));
        realtimeHub.publishAfterCommit(new RealtimeSignal(RealtimeChannels.user(userId), seq));
        return toView(event);
    }

    @Transactional(readOnly = true)
    public PageResult<UserEventView> list(
            long userId, int page, int size, Boolean unreadOnly, String eventType) {
        validatePage(page, size);
        String filterType = normalizeEventTypeFilter(eventType);
        boolean unread = Boolean.TRUE.equals(unreadOnly);
        Pageable pageable = PageRequest.of(page, size);
        Page<UserEventEntity> result;
        if (filterType != null && unread) {
            result = eventRepository.findByUserIdAndEventTypeAndReadAtIsNullOrderBySeqDesc(
                    userId, filterType, pageable);
        } else if (filterType != null) {
            result = eventRepository.findByUserIdAndEventTypeOrderBySeqDesc(
                    userId, filterType, pageable);
        } else if (unread) {
            result = eventRepository.findByUserIdAndReadAtIsNullOrderBySeqDesc(userId, pageable);
        } else {
            result = eventRepository.findByUserIdOrderBySeqDesc(userId, pageable);
        }
        List<UserEventView> items = result.getContent().stream()
                .map(this::toView)
                .toList();
        return new PageResult<>(items, page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public UserEventView get(long eventId, long userId) {
        return toView(loadOwned(eventId, userId));
    }

    @Transactional
    public UserEventView markRead(long eventId, long userId) {
        UserEventEntity event = loadOwned(eventId, userId);
        event.markRead(clock.instant());
        return toView(eventRepository.save(event));
    }

    @Transactional
    public int markAllRead(long userId) {
        return eventRepository.markAllRead(userId, clock.instant());
    }

    @Transactional(readOnly = true)
    public long unreadCount(long userId) {
        return eventRepository.countByUserIdAndReadAtIsNull(userId);
    }

    @Transactional(readOnly = true)
    public UserEventFeed listAfter(long userId, long afterSeq, int limit) {
        if (afterSeq < 0) {
            throw new ValidationException("INVALID_AFTER_SEQ", "afterSeq must not be negative.");
        }
        if (limit < 1 || limit > MAX_PAGE_SIZE) {
            throw new ValidationException(
                    "INVALID_USER_EVENT_LIMIT", "Event replay limit must be between 1 and 100.");
        }
        List<UserEventEntity> rows = eventRepository.findByUserIdAndSeqGreaterThanOrderBySeqAsc(
                userId, afterSeq, PageRequest.of(0, limit + 1));
        boolean hasMore = rows.size() > limit;
        List<UserEventEntity> pageItems = hasMore ? rows.subList(0, limit) : rows;
        return new UserEventFeed(
                pageItems.stream().map(this::toView).toList(), hasMore);
    }

    private UserEventEntity loadOwned(long eventId, long userId) {
        UserEventEntity event = eventRepository.findById(eventId)
                .orElseThrow(() -> new NotFoundException(
                        "USER_EVENT_NOT_FOUND", "User event was not found."));
        if (event.getUserId() != userId) {
            throw new ForbiddenException(
                    "USER_EVENT_ACCESS_DENIED", "You do not have access to this user event.");
        }
        return event;
    }

    private void ensureStreamRow(long userId) {
        if (streamRepository.existsById(userId)) {
            return;
        }
        try {
            requiresNewTransaction.executeWithoutResult(status ->
                    streamRepository.saveAndFlush(new UserEventStreamEntity(userId)));
        } catch (DataIntegrityViolationException exception) {
            if (!streamRepository.existsById(userId)) {
                throw exception;
            }
        }
    }

    private void validatePayload(String payloadJson) {
        if (!StringUtils.hasText(payloadJson)) {
            throw new ValidationException(
                    "INVALID_USER_EVENT_PAYLOAD", "User event payload is required.");
        }
        if (payloadJson.length() > MAX_PAYLOAD_LENGTH) {
            throw new ValidationException(
                    "INVALID_USER_EVENT_PAYLOAD",
                    "User event payload must not exceed " + MAX_PAYLOAD_LENGTH + " characters.");
        }
        JsonNode payload;
        try {
            payload = objectMapper.readTree(payloadJson);
        } catch (JacksonException exception) {
            throw new ValidationException(
                    "INVALID_USER_EVENT_PAYLOAD", "User event payload must be valid JSON.");
        }
        if (payload == null) {
            throw new ValidationException(
                    "INVALID_USER_EVENT_PAYLOAD", "User event payload must be valid JSON.");
        }
    }

    private static String requireEventType(String eventType) {
        if (!StringUtils.hasText(eventType)) {
            throw new ValidationException("INVALID_USER_EVENT_TYPE", "User event type is required.");
        }
        String normalized = eventType.trim();
        if (normalized.length() > MAX_EVENT_TYPE_LENGTH) {
            throw new ValidationException(
                    "INVALID_USER_EVENT_TYPE",
                    "User event type must not exceed " + MAX_EVENT_TYPE_LENGTH + " characters.");
        }
        return normalized;
    }

    private static String normalizeEventTypeFilter(String eventType) {
        if (!StringUtils.hasText(eventType)) {
            return null;
        }
        String normalized = eventType.trim();
        if (normalized.length() > MAX_EVENT_TYPE_LENGTH) {
            throw new ValidationException(
                    "INVALID_USER_EVENT_TYPE",
                    "User event type must not exceed " + MAX_EVENT_TYPE_LENGTH + " characters.");
        }
        return normalized;
    }

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException("INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
    }

    private UserEventView toView(UserEventEntity event) {
        return new UserEventView(
                event.getId(),
                event.getUserId(),
                event.getSeq(),
                event.getEventType(),
                readPayload(event),
                event.getCreatedAt(),
                event.getReadAt());
    }

    private JsonNode readPayload(UserEventEntity event) {
        try {
            return objectMapper.readTree(event.getPayloadJson());
        } catch (JacksonException exception) {
            throw new IllegalStateException(
                    "User event payload is not valid JSON: eventId=" + event.getId(), exception);
        }
    }
}
