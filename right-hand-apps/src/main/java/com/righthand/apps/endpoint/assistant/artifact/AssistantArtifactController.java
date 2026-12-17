package com.righthand.apps.endpoint.assistant.artifact;

import com.righthand.assistant.service.artifact.AssistantArtifactService;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.function.Function;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/assistant")
public class AssistantArtifactController {
    private final AssistantArtifactService artifactService;
    private final IdentityService identityService;

    public AssistantArtifactController(
            AssistantArtifactService artifactService, IdentityService identityService) {
        this.artifactService = artifactService;
        this.identityService = identityService;
    }

    @PostMapping("/sessions/{sessionId}/artifacts")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantArtifactService.ArtifactView create(
            @PathVariable long sessionId, @Valid @RequestBody CreateArtifactRequest request) {
        return artifactService.create(
                sessionId,
                request.title(),
                request.kind(),
                request.mimeType(),
                request.content(),
                request.media(),
                request.seriesKey(),
                request.episodeIndex(),
                request.runId(),
                identityService.currentPrincipal());
    }

    @GetMapping("/sessions/{sessionId}/artifacts")
    @PreAuthorize("hasAuthority('assistant:read')")
    public PageResponse<AssistantArtifactService.ArtifactView> list(
            @PathVariable long sessionId,
            @RequestParam(required = false) String kind,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                artifactService.list(sessionId, kind, page, size, identityService.currentPrincipal()),
                Function.identity());
    }

    @GetMapping("/artifacts/{artifactId}")
    @PreAuthorize("hasAuthority('assistant:read')")
    public AssistantArtifactService.ArtifactView get(@PathVariable long artifactId) {
        return artifactService.get(artifactId, identityService.currentPrincipal());
    }

    @GetMapping("/artifacts/{artifactId}/media")
    @PreAuthorize("hasAuthority('assistant:read')")
    public AssistantArtifactService.ArtifactMediaView media(@PathVariable long artifactId) {
        return artifactService.media(artifactId, identityService.currentPrincipal());
    }

    @GetMapping("/artifacts/{artifactId}/content")
    @PreAuthorize("hasAuthority('assistant:read')")
    public AssistantArtifactService.ArtifactContentView content(@PathVariable long artifactId) {
        return artifactService.content(artifactId, identityService.currentPrincipal());
    }

    @GetMapping("/artifacts/{artifactId}/reviews")
    @PreAuthorize("hasAuthority('assistant:read')")
    public PageResponse<AssistantArtifactService.ReviewView> listReviews(
            @PathVariable long artifactId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                artifactService.listReviews(
                        artifactId, page, size, identityService.currentPrincipal()),
                Function.identity());
    }

    @PostMapping("/artifacts/{artifactId}/reviews")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantArtifactService.ReviewView addReview(
            @PathVariable long artifactId, @Valid @RequestBody ReviewRequest request) {
        return artifactService.addReview(
                artifactId,
                request.status(),
                request.rating(),
                request.comment(),
                identityService.currentPrincipal());
    }

    @PostMapping("/artifacts/{artifactId}/sources")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantArtifactService.SourceView addSource(
            @PathVariable long artifactId, @Valid @RequestBody SourceRequest request) {
        return artifactService.addSource(
                artifactId,
                request.title(),
                request.locator(),
                request.content(),
                request.coverageStatus(),
                request.startOffset(),
                request.endOffset(),
                identityService.currentPrincipal());
    }

    @GetMapping("/artifacts/{artifactId}/source-coverage")
    @PreAuthorize("hasAuthority('assistant:read')")
    public AssistantArtifactService.SourceCoverageView sourceCoverage(@PathVariable long artifactId) {
        return artifactService.sourceCoverage(artifactId, identityService.currentPrincipal());
    }

    @GetMapping("/artifacts/{artifactId}/sources")
    @PreAuthorize("hasAuthority('assistant:read')")
    public PageResponse<AssistantArtifactService.SourceView> listSources(
            @PathVariable long artifactId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                artifactService.listSources(
                        artifactId, page, size, identityService.currentPrincipal()),
                Function.identity());
    }

    @GetMapping("/artifacts/{artifactId}/source-manifest")
    @PreAuthorize("hasAuthority('assistant:read')")
    public AssistantArtifactService.SourceManifestView sourceManifest(@PathVariable long artifactId) {
        return artifactService.sourceManifest(artifactId, identityService.currentPrincipal());
    }

    @GetMapping("/artifacts/{artifactId}/sources/{sourceId}/content")
    @PreAuthorize("hasAuthority('assistant:read')")
    public AssistantArtifactService.SourceContentView sourceContent(
            @PathVariable long artifactId, @PathVariable long sourceId) {
        return artifactService.sourceContent(
                artifactId, sourceId, identityService.currentPrincipal());
    }

    @GetMapping("/artifacts/{artifactId}/adoption-capabilities")
    @PreAuthorize("hasAuthority('assistant:read')")
    public AssistantArtifactService.AdoptionCapabilitiesView adoptionCapabilities(
            @PathVariable long artifactId) {
        return artifactService.adoptionCapabilities(artifactId, identityService.currentPrincipal());
    }

    @PostMapping("/artifacts/{artifactId}/adopt")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantArtifactService.AdoptionView adopt(
            @PathVariable long artifactId, @Valid @RequestBody AdoptRequest request) {
        return artifactService.adopt(
                artifactId,
                request.targetKind(),
                request.targetObjectId(),
                request.clientRequestId(),
                identityService.currentPrincipal());
    }

    @GetMapping("/artifacts/{artifactId}/series-adoption-capabilities")
    @PreAuthorize("hasAuthority('assistant:read')")
    public AssistantArtifactService.SeriesAdoptionCapabilitiesView seriesAdoptionCapabilities(
            @PathVariable long artifactId) {
        return artifactService.seriesAdoptionCapabilities(
                artifactId, identityService.currentPrincipal());
    }

    @PostMapping("/artifacts/{artifactId}/series-adopt")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantArtifactService.SeriesAdoptionCommitView adoptSeries(
            @PathVariable long artifactId, @Valid @RequestBody AdoptRequest request) {
        return artifactService.adoptSeries(
                artifactId,
                request.targetKind(),
                request.targetObjectId(),
                request.clientRequestId(),
                identityService.currentPrincipal());
    }

    public record CreateArtifactRequest(
            @NotBlank @Size(max = 300) String title,
            @NotBlank @Size(max = 32) String kind,
            @Size(max = 128) String mimeType,
            @Size(max = 200000) String content,
            JsonNode media,
            @Size(max = 128) String seriesKey,
            @Min(0) Integer episodeIndex,
            @Positive Long runId) {
    }

    public record ReviewRequest(
            @NotBlank @Size(max = 24) String status,
            @Min(1) @Max(5) Integer rating,
            @Size(max = 2000) String comment) {
    }

    public record SourceRequest(
            @Size(max = 300) String title,
            @NotBlank @Size(max = 1000) String locator,
            @NotBlank @Size(max = 200000) String content,
            @Size(max = 24) String coverageStatus,
            @Min(0) Integer startOffset,
            @Min(0) Integer endOffset) {
    }

    public record AdoptRequest(
            @NotBlank @Size(max = 40) String targetKind,
            @NotBlank @Size(max = 128) String targetObjectId,
            @NotBlank @Size(max = 128) String clientRequestId) {
    }
}
