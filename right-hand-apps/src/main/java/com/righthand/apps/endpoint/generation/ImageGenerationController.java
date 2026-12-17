package com.righthand.apps.endpoint.generation;

import com.righthand.generation.service.event.GenerationEventFeed;
import com.righthand.generation.service.event.GenerationEventView;
import com.righthand.generation.service.task.ImageGenerationService;
import com.righthand.generation.service.task.ImageGenerationView;
import com.righthand.generation.service.task.SubmitImageGenerationCommand;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/image-generations")
public class ImageGenerationController {
    private final ImageGenerationService generationService;
    private final IdentityService identityService;

    public ImageGenerationController(
            ImageGenerationService generationService,
            IdentityService identityService) {
        this.generationService = generationService;
        this.identityService = identityService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('generation:submit')")
    public ResponseEntity<ImageGenerationResponse> submit(@Valid @RequestBody SubmitImageGenerationRequest request) {
        ImageGenerationView task = generationService.submit(
                new SubmitImageGenerationCommand(
                        request.modelCode(),
                        request.prompt(),
                        request.size(),
                        request.idempotencyKey(),
                        request.workspaceId(),
                        request.nodeId()),
                identityService.currentPrincipal());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{taskId}")
                .buildAndExpand(task.id())
                .toUri();
        return ResponseEntity.created(location).body(toResponse(task));
    }

    @GetMapping("/{taskId}")
    @PreAuthorize("hasAuthority('generation:read')")
    public ImageGenerationResponse get(@PathVariable long taskId) {
        return toResponse(generationService.getTask(taskId, identityService.currentPrincipal()));
    }

    @PostMapping("/{taskId}/cancel")
    @PreAuthorize("hasAuthority('generation:submit')")
    public ImageGenerationResponse cancel(@PathVariable long taskId) {
        return toResponse(generationService.cancel(taskId, identityService.currentPrincipal()));
    }

    @GetMapping("/{taskId}/events")
    @PreAuthorize("hasAuthority('generation:read')")
    public EventFeedResponse events(
            @PathVariable long taskId,
            @RequestParam(defaultValue = "0") long afterSeq,
            @RequestParam(defaultValue = "100") int limit) {
        GenerationEventFeed feed = generationService.listEvents(
                taskId, afterSeq, limit, identityService.currentPrincipal());
        return new EventFeedResponse(
                feed.items().stream().map(ImageGenerationController::toEventResponse).toList(),
                feed.lastSeq(),
                feed.hasMore());
    }

    private static ImageGenerationResponse toResponse(ImageGenerationView task) {
        return new ImageGenerationResponse(
                task.id(),
                task.ownerUserId(),
                task.modelCode(),
                task.prompt(),
                task.size(),
                task.status(),
                task.billingStatus(),
                task.unitCost(),
                task.frozenAmount(),
                task.actualCost(),
                task.resultAssetId(),
                task.resultUrl(),
                task.errorCode(),
                task.errorMessage(),
                task.attemptCount(),
                task.createdAt(),
                task.updatedAt(),
                task.workspaceId(),
                task.nodeId());
    }

    private static EventResponse toEventResponse(GenerationEventView event) {
        return new EventResponse(event.seq(), event.eventType(), event.createdAt());
    }

    public record SubmitImageGenerationRequest(
            @NotBlank @Size(max = 128) String modelCode,
            @NotBlank @Size(max = 4000) String prompt,
            @NotBlank @Size(max = 32) String size,
            @NotBlank @Size(max = 128) String idempotencyKey,
            @Positive Long workspaceId,
            @Size(max = 128) String nodeId) {
    }

    public record ImageGenerationResponse(
            long id,
            long ownerUserId,
            String modelCode,
            String prompt,
            String size,
            String status,
            String billingStatus,
            BigDecimal unitCost,
            BigDecimal frozenAmount,
            BigDecimal actualCost,
            Long resultAssetId,
            String resultUrl,
            String errorCode,
            String errorMessage,
            int attemptCount,
            Instant createdAt,
            Instant updatedAt,
            Long workspaceId,
            String nodeId) {
    }

    public record EventResponse(long seq, String eventType, Instant createdAt) {
    }

    public record EventFeedResponse(List<EventResponse> items, long lastSeq, boolean hasMore) {
    }
}
