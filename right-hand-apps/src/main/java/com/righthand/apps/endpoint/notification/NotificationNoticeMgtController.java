package com.righthand.apps.endpoint.notification;

import com.righthand.identity.service.IdentityService;
import com.righthand.notification.service.notice.NotificationNoticeDraft;
import com.righthand.notification.service.notice.NotificationNoticeService;
import com.righthand.notification.service.notice.NotificationNoticeView;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/mgt/notices")
public class NotificationNoticeMgtController {
    private final NotificationNoticeService noticeService;
    private final IdentityService identityService;

    public NotificationNoticeMgtController(
            NotificationNoticeService noticeService, IdentityService identityService) {
        this.noticeService = noticeService;
        this.identityService = identityService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('notification:manage')")
    public PageResponse<NotificationNoticeResponse> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                noticeService.mgtList(status, category, keyword, page, size),
                NotificationNoticeMgtController::toResponse);
    }

    @GetMapping("/{noticeId}")
    @PreAuthorize("hasAuthority('notification:manage')")
    public NotificationNoticeResponse detail(@PathVariable long noticeId) {
        return toResponse(noticeService.mgtDetail(noticeId));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('notification:manage')")
    public ResponseEntity<NotificationNoticeResponse> create(
            @Valid @RequestBody SaveNotificationNoticeRequest request) {
        NotificationNoticeView notice = noticeService.create(
                identityService.currentPrincipal(), toDraft(request));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{noticeId}")
                .buildAndExpand(notice.id())
                .toUri();
        return ResponseEntity.created(location).body(toResponse(notice));
    }

    @PutMapping("/{noticeId}")
    @PreAuthorize("hasAuthority('notification:manage')")
    public NotificationNoticeResponse update(
            @PathVariable long noticeId,
            @Valid @RequestBody SaveNotificationNoticeRequest request) {
        return toResponse(noticeService.update(
                identityService.currentPrincipal(), noticeId, toDraft(request)));
    }

    @DeleteMapping("/{noticeId}")
    @PreAuthorize("hasAuthority('notification:manage')")
    public ResponseEntity<Void> delete(@PathVariable long noticeId) {
        noticeService.delete(noticeId);
        return ResponseEntity.noContent().build();
    }

    private static NotificationNoticeDraft toDraft(SaveNotificationNoticeRequest request) {
        return new NotificationNoticeDraft(
                request.title(),
                request.summary(),
                request.content(),
                request.category(),
                request.pinned(),
                request.sortOrder(),
                request.status(),
                request.startsAt(),
                request.endsAt());
    }

    private static NotificationNoticeResponse toResponse(NotificationNoticeView notice) {
        return new NotificationNoticeResponse(
                notice.id(),
                notice.title(),
                notice.summary(),
                notice.content(),
                notice.category(),
                notice.pinned(),
                notice.sortOrder(),
                notice.status(),
                notice.publishedAt(),
                notice.startsAt(),
                notice.endsAt(),
                notice.viewCount(),
                notice.createdBy(),
                notice.updatedBy(),
                notice.createdAt(),
                notice.updatedAt());
    }

    public record SaveNotificationNoticeRequest(
            @NotBlank @Size(max = 200) String title,
            @Size(max = 500) String summary,
            @NotBlank @Size(max = 50000) String content,
            @Size(max = 32) String category,
            Boolean pinned,
            @Min(0) @Max(100000) Integer sortOrder,
            @Size(max = 16) String status,
            Instant startsAt,
            Instant endsAt) {
    }

    public record NotificationNoticeResponse(
            long id,
            String title,
            String summary,
            String content,
            String category,
            boolean pinned,
            int sortOrder,
            String status,
            Instant publishedAt,
            Instant startsAt,
            Instant endsAt,
            long viewCount,
            long createdBy,
            long updatedBy,
            Instant createdAt,
            Instant updatedAt) {
    }
}
