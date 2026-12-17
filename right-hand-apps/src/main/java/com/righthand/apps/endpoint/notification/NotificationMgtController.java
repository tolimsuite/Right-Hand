package com.righthand.apps.endpoint.notification;

import com.righthand.identity.service.IdentityService;
import com.righthand.notification.service.campaign.NotificationCampaignDraft;
import com.righthand.notification.service.campaign.NotificationCampaignService;
import com.righthand.notification.service.campaign.NotificationCampaignView;
import com.righthand.notification.service.recipient.NotificationRecipientDirectory;
import com.righthand.notification.service.recipient.NotificationRecipientView;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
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
@RequestMapping(ApiPaths.API_PATH + "/mgt/notifications")
public class NotificationMgtController {
    private final NotificationCampaignService campaignService;
    private final NotificationRecipientDirectory recipientDirectory;
    private final IdentityService identityService;

    public NotificationMgtController(
            NotificationCampaignService campaignService,
            NotificationRecipientDirectory recipientDirectory,
            IdentityService identityService) {
        this.campaignService = campaignService;
        this.recipientDirectory = recipientDirectory;
        this.identityService = identityService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('notification:manage')")
    public PageResponse<NotificationCampaignResponse> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                campaignService.list(status, keyword, page, size),
                NotificationMgtController::toResponse);
    }

    @GetMapping("/recipients")
    @PreAuthorize("hasAuthority('notification:manage')")
    public PageResponse<NotificationRecipientResponse> recipients(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                recipientDirectory.searchRecipients(keyword, page, size),
                NotificationMgtController::toRecipientResponse);
    }

    @GetMapping("/{campaignId}")
    @PreAuthorize("hasAuthority('notification:manage')")
    public NotificationCampaignResponse detail(@PathVariable long campaignId) {
        return toResponse(campaignService.detail(campaignId));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('notification:manage')")
    public ResponseEntity<NotificationCampaignResponse> create(
            @Valid @RequestBody CreateNotificationCampaignRequest request) {
        NotificationCampaignView campaign = campaignService.create(
                identityService.currentPrincipal(),
                toDraft(
                        request.title(),
                        request.content(),
                        request.recipientType(),
                        request.recipientUserIds(),
                        request.scheduledAt()));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{campaignId}")
                .buildAndExpand(campaign.id())
                .toUri();
        return ResponseEntity.created(location).body(toResponse(campaign));
    }

    @PutMapping("/{campaignId}")
    @PreAuthorize("hasAuthority('notification:manage')")
    public NotificationCampaignResponse update(
            @PathVariable long campaignId,
            @Valid @RequestBody UpdateNotificationCampaignRequest request) {
        return toResponse(campaignService.update(
                identityService.currentPrincipal(),
                campaignId,
                request.expectedVersion(),
                toDraft(
                        request.title(),
                        request.content(),
                        request.recipientType(),
                        request.recipientUserIds(),
                        request.scheduledAt())));
    }

    @PostMapping("/{campaignId}/publish")
    @PreAuthorize("hasAuthority('notification:manage')")
    public NotificationCampaignResponse publish(
            @PathVariable long campaignId,
            @Valid @RequestBody PublishNotificationCampaignRequest request) {
        return toResponse(campaignService.publish(
                identityService.currentPrincipal(),
                campaignId,
                request.expectedVersion(),
                request.scheduledAt()));
    }

    @PostMapping("/{campaignId}/withdraw")
    @PreAuthorize("hasAuthority('notification:manage')")
    public NotificationCampaignResponse withdraw(
            @PathVariable long campaignId,
            @Valid @RequestBody NotificationCampaignActionRequest request) {
        return toResponse(campaignService.withdraw(
                identityService.currentPrincipal(), campaignId, request.expectedVersion()));
    }

    @PostMapping("/{campaignId}/cancel-schedule")
    @PreAuthorize("hasAuthority('notification:manage')")
    public NotificationCampaignResponse cancelSchedule(
            @PathVariable long campaignId,
            @Valid @RequestBody NotificationCampaignActionRequest request) {
        return toResponse(campaignService.cancelSchedule(
                identityService.currentPrincipal(), campaignId, request.expectedVersion()));
    }

    private static NotificationCampaignDraft toDraft(
            String title,
            String content,
            String recipientType,
            List<Long> recipientUserIds,
            Instant scheduledAt) {
        return new NotificationCampaignDraft(
                title, content, recipientType, recipientUserIds, scheduledAt);
    }

    private static NotificationCampaignResponse toResponse(NotificationCampaignView campaign) {
        return new NotificationCampaignResponse(
                campaign.id(),
                campaign.title(),
                campaign.content(),
                campaign.recipientType(),
                campaign.status(),
                campaign.recipientCount(),
                campaign.recipientUserIds(),
                campaign.scheduledAt(),
                campaign.publishedAt(),
                campaign.withdrawnAt(),
                campaign.createdBy(),
                campaign.updatedBy(),
                campaign.createdAt(),
                campaign.updatedAt(),
                campaign.version());
    }

    private static NotificationRecipientResponse toRecipientResponse(NotificationRecipientView recipient) {
        return new NotificationRecipientResponse(
                recipient.id(),
                recipient.username(),
                recipient.email(),
                recipient.avatarUrl(),
                recipient.status());
    }

    public record CreateNotificationCampaignRequest(
            @NotBlank @Size(max = 200) String title,
            @NotBlank @Size(max = 1000) String content,
            @NotBlank @Size(max = 16) String recipientType,
            @Size(max = 5000) List<@NotNull @Positive Long> recipientUserIds,
            Instant scheduledAt) {
    }

    public record UpdateNotificationCampaignRequest(
            @NotNull @Positive Long expectedVersion,
            @NotBlank @Size(max = 200) String title,
            @NotBlank @Size(max = 1000) String content,
            @NotBlank @Size(max = 16) String recipientType,
            @Size(max = 5000) List<@NotNull @Positive Long> recipientUserIds,
            Instant scheduledAt) {
    }

    public record PublishNotificationCampaignRequest(
            @NotNull @Positive Long expectedVersion, Instant scheduledAt) {
    }

    public record NotificationCampaignActionRequest(@NotNull @Positive Long expectedVersion) {
    }

    public record NotificationCampaignResponse(
            long id,
            String title,
            String content,
            String recipientType,
            String status,
            long recipientCount,
            List<Long> recipientUserIds,
            Instant scheduledAt,
            Instant publishedAt,
            Instant withdrawnAt,
            long createdBy,
            long updatedBy,
            Instant createdAt,
            Instant updatedAt,
            long version) {
    }

    public record NotificationRecipientResponse(
            long id,
            String username,
            String email,
            String avatarUrl,
            String status) {
    }
}
