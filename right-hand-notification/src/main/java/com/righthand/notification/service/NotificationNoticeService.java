package com.righthand.notification.service;

import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.notification.infrastructure.persistence.NotificationNoticeEntity;
import com.righthand.notification.infrastructure.persistence.NotificationNoticeQueryRepository;
import com.righthand.notification.infrastructure.persistence.NotificationNoticeRepository;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class NotificationNoticeService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_KEYWORD_LENGTH = 100;
    private static final Set<String> CATEGORIES = Set.of(
            NotificationNoticeEntity.CATEGORY_SYSTEM,
            NotificationNoticeEntity.CATEGORY_ACTIVITY,
            NotificationNoticeEntity.CATEGORY_UPDATE);
    private static final Set<String> STATUSES = Set.of(
            NotificationNoticeEntity.STATUS_DRAFT,
            NotificationNoticeEntity.STATUS_PUBLISHED);

    private final NotificationNoticeRepository noticeRepository;
    private final NotificationNoticeQueryRepository queryRepository;
    private final Clock clock;

    public NotificationNoticeService(
            NotificationNoticeRepository noticeRepository,
            NotificationNoticeQueryRepository queryRepository,
            Clock clock) {
        this.noticeRepository = noticeRepository;
        this.queryRepository = queryRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResult<NotificationNoticeView> adminList(
            String status, String category, String keyword, int page, int size) {
        validatePage(page, size);
        String normalizedStatus = normalizeOptionalStatus(status);
        String normalizedCategory = normalizeOptionalCategory(category);
        String normalizedKeyword = normalizeKeyword(keyword);
        Page<NotificationNoticeEntity> result = queryRepository.searchAdmin(
                normalizedStatus, normalizedCategory, normalizedKeyword, PageRequest.of(page, size));
        List<NotificationNoticeView> items =
                result.getContent().stream().map(NotificationNoticeService::toView).toList();
        return new PageResult<>(items, page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public NotificationNoticeView adminDetail(long noticeId) {
        return toView(requireNotice(noticeId));
    }

    @Transactional
    public NotificationNoticeView create(LocalPrincipal actor, NotificationNoticeDraft draft) {
        Instant now = clock.instant();
        NotificationNoticeEntity notice = new NotificationNoticeEntity(
                actor.id(),
                draft.title().trim(),
                trimToNull(draft.summary()),
                draft.content(),
                normalizeDraftCategory(draft.category()),
                Boolean.TRUE.equals(draft.pinned()),
                draft.sortOrder() == null ? 0 : draft.sortOrder(),
                normalizeDraftStatus(draft.status()),
                draft.startsAt(),
                draft.endsAt(),
                now);
        validateTimeRange(draft.startsAt(), draft.endsAt());
        noticeRepository.save(notice);
        return toView(notice);
    }

    @Transactional
    public NotificationNoticeView update(
            LocalPrincipal actor, long noticeId, NotificationNoticeDraft draft) {
        NotificationNoticeEntity notice = requireNotice(noticeId);
        validateTimeRange(draft.startsAt(), draft.endsAt());
        notice.update(
                draft.title().trim(),
                trimToNull(draft.summary()),
                draft.content(),
                normalizeDraftCategory(draft.category()),
                Boolean.TRUE.equals(draft.pinned()),
                draft.sortOrder() == null ? 0 : draft.sortOrder(),
                normalizeDraftStatus(draft.status()),
                draft.startsAt(),
                draft.endsAt(),
                actor.id(),
                clock.instant());
        noticeRepository.save(notice);
        return toView(notice);
    }

    @Transactional
    public void delete(long noticeId) {
        noticeRepository.delete(requireNotice(noticeId));
    }

    @Transactional(readOnly = true)
    public PageResult<NotificationNoticeSummaryView> listVisible(
            String category, String keyword, int page, int size) {
        validatePage(page, size);
        String normalizedCategory = normalizeOptionalCategory(category);
        String normalizedKeyword = normalizeKeyword(keyword);
        Page<NotificationNoticeEntity> result = queryRepository.searchVisible(
                normalizedCategory,
                normalizedKeyword,
                clock.instant(),
                PageRequest.of(page, size));
        List<NotificationNoticeSummaryView> items = result.getContent().stream()
                .map(NotificationNoticeService::toSummaryView)
                .toList();
        return new PageResult<>(items, page, size, result.getTotalElements());
    }

    @Transactional
    public NotificationNoticeDetailView detailVisible(long noticeId) {
        NotificationNoticeEntity notice = requireNotice(noticeId);
        if (!isVisible(notice, clock.instant())) {
            throw noticeNotFound();
        }
        notice.registerView();
        noticeRepository.save(notice);
        return toDetailView(notice);
    }

    private NotificationNoticeEntity requireNotice(long noticeId) {
        return noticeRepository.findById(noticeId).orElseThrow(NotificationNoticeService::noticeNotFound);
    }

    private static boolean isVisible(NotificationNoticeEntity notice, Instant now) {
        return NotificationNoticeEntity.STATUS_PUBLISHED.equals(notice.getStatus())
                && (notice.getPublishedAt() == null || !notice.getPublishedAt().isAfter(now))
                && (notice.getStartsAt() == null || !notice.getStartsAt().isAfter(now))
                && (notice.getEndsAt() == null || notice.getEndsAt().isAfter(now));
    }

    private static void validateTimeRange(Instant startsAt, Instant endsAt) {
        if (startsAt != null && endsAt != null && startsAt.isAfter(endsAt)) {
            throw new ValidationException(
                    "INVALID_NOTICE_TIME_RANGE", "startsAt must not be after endsAt.");
        }
    }

    private static String normalizeDraftCategory(String category) {
        if (!StringUtils.hasText(category)) {
            return NotificationNoticeEntity.CATEGORY_SYSTEM;
        }
        return requireCategory(category);
    }

    private static String normalizeDraftStatus(String status) {
        if (!StringUtils.hasText(status)) {
            return NotificationNoticeEntity.STATUS_DRAFT;
        }
        return requireStatus(status);
    }

    private static String normalizeOptionalCategory(String category) {
        if (!StringUtils.hasText(category)) {
            return null;
        }
        return requireCategory(category);
    }

    private static String normalizeOptionalStatus(String status) {
        if (!StringUtils.hasText(status)) {
            return null;
        }
        return requireStatus(status);
    }

    private static String requireCategory(String category) {
        String normalized = category.trim().toUpperCase(Locale.ROOT);
        if (!CATEGORIES.contains(normalized)) {
            throw new ValidationException(
                    "INVALID_NOTICE_CATEGORY", "Notice category must be one of SYSTEM, ACTIVITY, UPDATE.");
        }
        return normalized;
    }

    private static String requireStatus(String status) {
        String normalized = status.trim().toUpperCase(Locale.ROOT);
        if (!STATUSES.contains(normalized)) {
            throw new ValidationException(
                    "INVALID_NOTICE_STATUS", "Notice status must be one of DRAFT, PUBLISHED.");
        }
        return normalized;
    }

    private static String normalizeKeyword(String keyword) {
        if (!StringUtils.hasText(keyword)) {
            return null;
        }
        String trimmed = keyword.trim();
        if (trimmed.length() > MAX_KEYWORD_LENGTH) {
            throw new ValidationException(
                    "INVALID_KEYWORD", "Keyword must not exceed " + MAX_KEYWORD_LENGTH + " characters.");
        }
        return trimmed;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException("INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
    }

    private static NotificationNoticeView toView(NotificationNoticeEntity notice) {
        return new NotificationNoticeView(
                notice.getId(),
                notice.getTitle(),
                notice.getSummary(),
                notice.getContent(),
                notice.getCategory(),
                notice.isPinned(),
                notice.getSortOrder(),
                notice.getStatus(),
                notice.getPublishedAt(),
                notice.getStartsAt(),
                notice.getEndsAt(),
                notice.getViewCount(),
                notice.getCreatedBy(),
                notice.getUpdatedBy(),
                notice.getCreatedAt(),
                notice.getUpdatedAt());
    }

    private static NotificationNoticeSummaryView toSummaryView(NotificationNoticeEntity notice) {
        return new NotificationNoticeSummaryView(
                notice.getId(),
                notice.getTitle(),
                notice.getSummary(),
                notice.getCategory(),
                notice.isPinned(),
                notice.getSortOrder(),
                notice.getPublishedAt(),
                notice.getViewCount());
    }

    private static NotificationNoticeDetailView toDetailView(NotificationNoticeEntity notice) {
        return new NotificationNoticeDetailView(
                notice.getId(),
                notice.getTitle(),
                notice.getSummary(),
                notice.getContent(),
                notice.getCategory(),
                notice.isPinned(),
                notice.getSortOrder(),
                notice.getPublishedAt(),
                notice.getStartsAt(),
                notice.getEndsAt(),
                notice.getViewCount());
    }

    private static NotFoundException noticeNotFound() {
        return new NotFoundException("NOTICE_NOT_FOUND", "Notice was not found.");
    }
}
