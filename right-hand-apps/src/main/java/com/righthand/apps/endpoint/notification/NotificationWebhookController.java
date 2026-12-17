package com.righthand.apps.endpoint.notification;

import com.righthand.identity.service.IdentityService;
import com.righthand.notification.service.webhook.NotificationWebhookService;
import com.righthand.notification.service.webhook.NotificationWebhookView;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/notifications/webhooks")
public class NotificationWebhookController {
    private static final int MAX_URL_LENGTH = 2048;

    private final NotificationWebhookService webhookService;
    private final IdentityService identityService;

    public NotificationWebhookController(
            NotificationWebhookService webhookService,
            IdentityService identityService) {
        this.webhookService = webhookService;
        this.identityService = identityService;
    }

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<NotificationWebhookResponse> create(
            @Valid @RequestBody CreateWebhookRequest request) {
        NotificationWebhookView webhook = webhookService.createWebhook(
                identityService.currentPrincipal(), request.url());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{webhookId}")
                .buildAndExpand(webhook.id())
                .toUri();
        return ResponseEntity.created(location).body(toResponse(webhook));
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public PageResponse<NotificationWebhookResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                webhookService.listWebhooks(identityService.currentPrincipal(), page, size),
                NotificationWebhookController::toResponse);
    }

    @DeleteMapping("/{webhookId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> delete(@PathVariable long webhookId) {
        webhookService.disableWebhook(identityService.currentPrincipal(), webhookId);
        return ResponseEntity.noContent().build();
    }

    private static NotificationWebhookResponse toResponse(NotificationWebhookView webhook) {
        return new NotificationWebhookResponse(
                webhook.id(), webhook.url(), webhook.enabled(), webhook.createdAt());
    }

    public record CreateWebhookRequest(@NotBlank @Size(max = MAX_URL_LENGTH) String url) {
    }

    public record NotificationWebhookResponse(
            long id,
            String url,
            boolean enabled,
            Instant createdAt) {
    }
}
