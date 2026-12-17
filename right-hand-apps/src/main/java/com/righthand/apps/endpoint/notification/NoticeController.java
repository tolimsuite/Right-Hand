package com.righthand.apps.endpoint.notification;

import com.righthand.notification.service.notice.NotificationNoticeDetailView;
import com.righthand.notification.service.notice.NotificationNoticeService;
import com.righthand.notification.service.notice.NotificationNoticeSummaryView;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import java.time.Instant;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/notices")
public class NoticeController {
    private final NotificationNoticeService noticeService;

    public NoticeController(NotificationNoticeService noticeService) {
        this.noticeService = noticeService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public PageResponse<NoticeSummaryResponse> list(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                noticeService.listVisible(category, keyword, page, size),
                NoticeController::toSummaryResponse);
    }

    @GetMapping("/{noticeId}")
    @PreAuthorize("isAuthenticated()")
    public NoticeDetailResponse detail(@PathVariable long noticeId) {
        return toDetailResponse(noticeService.detailVisible(noticeId));
    }

    private static NoticeSummaryResponse toSummaryResponse(NotificationNoticeSummaryView notice) {
        return new NoticeSummaryResponse(
                notice.id(),
                notice.title(),
                notice.summary(),
                notice.category(),
                notice.pinned(),
                notice.sortOrder(),
                notice.publishedAt(),
                notice.viewCount());
    }

    private static NoticeDetailResponse toDetailResponse(NotificationNoticeDetailView notice) {
        return new NoticeDetailResponse(
                notice.id(),
                notice.title(),
                notice.summary(),
                notice.content(),
                notice.category(),
                notice.pinned(),
                notice.sortOrder(),
                notice.publishedAt(),
                notice.startsAt(),
                notice.endsAt(),
                notice.viewCount());
    }

    public record NoticeSummaryResponse(
            long id,
            String title,
            String summary,
            String category,
            boolean pinned,
            int sortOrder,
            Instant publishedAt,
            long viewCount) {
    }

    public record NoticeDetailResponse(
            long id,
            String title,
            String summary,
            String content,
            String category,
            boolean pinned,
            int sortOrder,
            Instant publishedAt,
            Instant startsAt,
            Instant endsAt,
            long viewCount) {
    }
}
