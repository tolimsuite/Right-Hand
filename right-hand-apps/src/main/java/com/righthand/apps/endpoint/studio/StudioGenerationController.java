package com.righthand.apps.endpoint.studio;

import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import com.righthand.studio.service.generation.StudioGenerationJobCommand;
import com.righthand.studio.service.generation.StudioGenerationJobView;
import com.righthand.studio.service.generation.StudioGenerationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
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
@RequestMapping(ApiPaths.API_PATH + "/studio")
public class StudioGenerationController {
    private final StudioGenerationService generationService;
    private final IdentityService identityService;

    public StudioGenerationController(
            StudioGenerationService generationService, IdentityService identityService) {
        this.generationService = generationService;
        this.identityService = identityService;
    }

    @PostMapping("/episodes/{episodeId}/generation-jobs")
    @PreAuthorize("hasAuthority('studio:write')")
    public ResponseEntity<GenerationJobResponse> submit(
            @PathVariable long episodeId,
            @Valid @RequestBody CreateGenerationJobRequest request) {
        StudioGenerationJobView job = generationService.submitJob(
                episodeId,
                new StudioGenerationJobCommand(
                        request.stage(),
                        request.artifactType(),
                        request.modelCode(),
                        request.input(),
                        request.size(),
                        request.workspaceId(),
                        request.nodeId(),
                        request.clientRequestId()),
                identityService.currentPrincipal());
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(ApiPaths.API_PATH + "/studio/generation-jobs/{jobId}")
                .buildAndExpand(job.id())
                .toUri();
        return ResponseEntity.created(location).body(toResponse(job));
    }

    @GetMapping("/generation-jobs/{jobId}")
    @PreAuthorize("hasAuthority('studio:read')")
    public GenerationJobResponse get(@PathVariable long jobId) {
        return toResponse(generationService.getJob(jobId, identityService.currentPrincipal()));
    }

    @PostMapping("/generation-jobs/{jobId}/cancel")
    @PreAuthorize("hasAuthority('studio:write')")
    public GenerationJobResponse cancel(@PathVariable long jobId) {
        return toResponse(generationService.cancelJob(jobId, identityService.currentPrincipal()));
    }

    @PostMapping("/generation-jobs/{jobId}/retry")
    @PreAuthorize("hasAuthority('studio:write')")
    public GenerationJobResponse retry(@PathVariable long jobId) {
        return toResponse(generationService.retryJob(jobId, identityService.currentPrincipal()));
    }

    @GetMapping("/episodes/{episodeId}/generation-jobs")
    @PreAuthorize("hasAuthority('studio:read')")
    public PageResponse<GenerationJobResponse> list(
            @PathVariable long episodeId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                generationService.listJobs(episodeId, page, size, identityService.currentPrincipal()),
                StudioGenerationController::toResponse);
    }

    private static GenerationJobResponse toResponse(StudioGenerationJobView job) {
        return new GenerationJobResponse(
                job.id(),
                job.episodeId(),
                job.stage(),
                job.artifactType(),
                job.modelCode(),
                job.clientRequestId(),
                job.input(),
                job.size(),
                job.workspaceId(),
                job.nodeId(),
                job.status(),
                job.billingStatus(),
                job.attemptNumber(),
                job.appliedStageRevision(),
                job.unitCost(),
                job.actualCost(),
                job.generationTaskId(),
                job.resultAssetId(),
                job.resultText(),
                job.resultJson(),
                job.errorCode(),
                job.errorMessage(),
                job.createdAt(),
                job.updatedAt(),
                job.completedAt());
    }

    public record CreateGenerationJobRequest(
            String stage,
            String artifactType,
            @NotBlank @Size(max = 128) String modelCode,
            @NotBlank @Size(max = 100000) String input,
            @Size(max = 32) String size,
            @Positive Long workspaceId,
            @Size(max = 128) String nodeId,
            @NotBlank @Size(max = 128) String clientRequestId) {
    }

    public record GenerationJobResponse(
            long id,
            long episodeId,
            String stage,
            String artifactType,
            String modelCode,
            String clientRequestId,
            String input,
            String size,
            Long workspaceId,
            String nodeId,
            String status,
            String billingStatus,
            int attemptNumber,
            Long appliedStageRevision,
            BigDecimal unitCost,
            BigDecimal actualCost,
            Long generationTaskId,
            Long resultAssetId,
            String resultText,
            String resultJson,
            String errorCode,
            String errorMessage,
            Instant createdAt,
            Instant updatedAt,
            Instant completedAt) {
    }
}
