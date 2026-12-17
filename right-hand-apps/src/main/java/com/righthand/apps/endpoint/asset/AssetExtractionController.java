package com.righthand.apps.endpoint.asset;

import com.righthand.asset.service.extraction.AssetExtractionService;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import java.util.Map;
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
@RequestMapping(ApiPaths.API_PATH + "/asset-extractions")
public class AssetExtractionController {
    private final AssetExtractionService extractionService;
    private final IdentityService identityService;

    public AssetExtractionController(
            AssetExtractionService extractionService, IdentityService identityService) {
        this.extractionService = extractionService;
        this.identityService = identityService;
    }

    @PostMapping("/estimate")
    @PreAuthorize("hasAuthority('asset:extract')")
    public AssetExtractionService.ExtractionEstimateView estimate(
            @Valid @RequestBody EstimateRequest request) {
        return extractionService.estimate(
                identityService.currentPrincipal(),
                new AssetExtractionService.EstimateCommand(
                        request.projectId(),
                        request.episodeId(),
                        request.extractTypes(),
                        request.extractScope(),
                        request.overwrite()));
    }

    @PostMapping("/parallel")
    @PreAuthorize("hasAuthority('asset:extract')")
    public ResponseEntity<AssetExtractionService.ExtractionJobView> parallel(
            @Valid @RequestBody ParallelExtractRequest request) {
        return created(extractionService.submitParallel(
                identityService.currentPrincipal(),
                new AssetExtractionService.ParallelExtractCommand(
                        request.projectId(),
                        request.episodeId(),
                        request.extractTypes(),
                        request.extractScope(),
                        request.agentCodes(),
                        request.modelCodes(),
                        request.overwrite())));
    }

    @PostMapping("/forms/generate")
    @PreAuthorize("hasAuthority('asset:extract')")
    public ResponseEntity<AssetExtractionService.ExtractionJobView> generateForm(
            @Valid @RequestBody FormGenerateRequest request) {
        return created(extractionService.submitFormGenerate(
                identityService.currentPrincipal(),
                new AssetExtractionService.FormGenerateCommand(
                        request.assetIds(), request.agentCode(), request.modelCode())));
    }

    @PostMapping("/forms/generate-image")
    @PreAuthorize("hasAuthority('asset:extract')")
    public ResponseEntity<AssetExtractionService.ExtractionJobView> generateFormImage(
            @Valid @RequestBody FormImageRequest request) {
        return created(extractionService.submitFormImage(
                identityService.currentPrincipal(),
                new AssetExtractionService.FormImageCommand(
                        request.formIds(),
                        request.agentCode(),
                        request.modelCode(),
                        request.resolution(),
                        request.aspectRatio())));
    }

    @PostMapping("/forms/generate-card-image")
    @PreAuthorize("hasAuthority('asset:extract')")
    public ResponseEntity<AssetExtractionService.ExtractionJobView> generateCardImage(
            @Valid @RequestBody CardImageRequest request) {
        return created(extractionService.submitCardImage(
                identityService.currentPrincipal(),
                new AssetExtractionService.CardImageCommand(
                        request.imageIds(),
                        request.agentCode(),
                        request.modelCode(),
                        request.resolution(),
                        request.aspectRatio())));
    }

    @PostMapping("/forms/generate-multi-view-image")
    @PreAuthorize("hasAuthority('asset:extract')")
    public ResponseEntity<AssetExtractionService.ExtractionJobView> generateMultiViewImage(
            @Valid @RequestBody MultiViewImageRequest request) {
        return created(extractionService.submitMultiViewImage(
                identityService.currentPrincipal(),
                new AssetExtractionService.MultiViewImageCommand(
                        request.formId(),
                        request.imageUrl(),
                        request.anglePrompt(),
                        request.modelCode(),
                        request.aspectRatio())));
    }

    @PostMapping("/forms/generate-creation-image")
    @PreAuthorize("hasAuthority('asset:extract')")
    public ResponseEntity<AssetExtractionService.ExtractionJobView> generateCreationImage(
            @Valid @RequestBody EditChatImageRequest request) {
        return created(extractionService.submitEditChatImage(
                identityService.currentPrincipal(),
                new AssetExtractionService.EditChatImageCommand(
                        request.formId(),
                        request.genMode(),
                        request.referenceImages(),
                        request.prompt(),
                        request.modelCode(),
                        request.aspectRatio(),
                        request.size(),
                        request.imageCount())));
    }

    @GetMapping("/{jobId}")
    @PreAuthorize("hasAuthority('asset:extract:read')")
    public AssetExtractionService.ExtractionJobView get(@PathVariable long jobId) {
        return extractionService.getJob(jobId, identityService.currentPrincipal());
    }

    @GetMapping
    @PreAuthorize("hasAuthority('asset:extract:read')")
    public PageResponse<AssetExtractionService.ExtractionJobView> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String jobType,
            @RequestParam(required = false) String status) {
        return PageResponse.from(
                extractionService.listJobs(
                        identityService.currentPrincipal(), page, size, jobType, status),
                view -> view);
    }

    private ResponseEntity<AssetExtractionService.ExtractionJobView> created(
            AssetExtractionService.ExtractionJobView job) {
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(ApiPaths.API_PATH + "/asset-extractions/{jobId}")
                .buildAndExpand(job.id())
                .toUri();
        return ResponseEntity.created(location).body(job);
    }

    public record EstimateRequest(
            @NotNull @Positive Long projectId,
            Long episodeId,
            @Size(max = 3) List<@NotBlank String> extractTypes,
            String extractScope,
            Boolean overwrite) {
    }

    public record ParallelExtractRequest(
            @NotNull @Positive Long projectId,
            Long episodeId,
            @Size(max = 3) List<@NotBlank String> extractTypes,
            String extractScope,
            Map<String, String> agentCodes,
            Map<String, String> modelCodes,
            Boolean overwrite) {
    }

    public record FormGenerateRequest(
            @NotEmpty @Size(max = 100) List<@NotNull @Positive Long> assetIds,
            @Size(max = 128) String agentCode,
            @Size(max = 128) String modelCode) {
    }

    public record FormImageRequest(
            @NotEmpty @Size(max = 100) List<@NotNull @Positive Long> formIds,
            @Size(max = 128) String agentCode,
            @NotBlank @Size(max = 128) String modelCode,
            @Size(max = 32) String resolution,
            @Size(max = 32) String aspectRatio) {
    }

    public record CardImageRequest(
            @NotEmpty @Size(max = 100) List<@NotNull @Positive Long> imageIds,
            @Size(max = 128) String agentCode,
            @NotBlank @Size(max = 128) String modelCode,
            @Size(max = 32) String resolution,
            @Size(max = 32) String aspectRatio) {
    }

    public record MultiViewImageRequest(
            @NotNull @Positive Long formId,
            @Size(max = 1024) String imageUrl,
            @Size(max = 4000) String anglePrompt,
            @NotBlank @Size(max = 128) String modelCode,
            @Size(max = 32) String aspectRatio) {
    }

    public record EditChatImageRequest(
            @NotNull @Positive Long formId,
            @Size(max = 32) String genMode,
            @Size(max = 10) List<@Size(max = 1024) String> referenceImages,
            @NotBlank @Size(max = 4000) String prompt,
            @NotBlank @Size(max = 128) String modelCode,
            @Size(max = 32) String aspectRatio,
            @Size(max = 32) String size,
            @Min(1) @Max(8) Integer imageCount) {
    }
}
