package com.righthand.apps.endpoint.studio;

import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import com.righthand.studio.service.episode.StudioEpisodeDetailView;
import com.righthand.studio.service.episode.StudioEpisodeView;
import com.righthand.studio.service.work.StudioService;
import com.righthand.studio.service.stage.StudioStageSummaryView;
import com.righthand.studio.service.stage.StudioStageView;
import com.righthand.studio.service.work.StudioWorkDetailView;
import com.righthand.studio.service.work.StudioWorkMetadata;
import com.righthand.studio.service.work.StudioWorkView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import java.util.List;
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
@RequestMapping(ApiPaths.API_PATH + "/studio")
public class StudioController {
    private final StudioService studioService;
    private final IdentityService identityService;

    public StudioController(StudioService studioService, IdentityService identityService) {
        this.studioService = studioService;
        this.identityService = identityService;
    }

    @PostMapping("/works")
    @PreAuthorize("hasAuthority('studio:write')")
    public ResponseEntity<WorkDetailResponse> createWork(@Valid @RequestBody CreateWorkRequest request) {
        StudioWorkDetailView work = studioService.createWork(
                toMetadata(request), identityService.currentPrincipal());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{workId}")
                .buildAndExpand(work.id())
                .toUri();
        return ResponseEntity.created(location).body(toWorkDetailResponse(work));
    }

    @GetMapping("/works")
    @PreAuthorize("hasAuthority('studio:read')")
    public PageResponse<WorkResponse> listWorks(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                studioService.listWorks(page, size, identityService.currentPrincipal()),
                StudioController::toWorkResponse);
    }

    @GetMapping("/works/{workId}")
    @PreAuthorize("hasAuthority('studio:read')")
    public WorkDetailResponse getWork(@PathVariable long workId) {
        return toWorkDetailResponse(studioService.getWork(workId, identityService.currentPrincipal()));
    }

    @PutMapping("/works/{workId}")
    @PreAuthorize("hasAuthority('studio:write')")
    public WorkDetailResponse updateWork(
            @PathVariable long workId, @Valid @RequestBody UpdateWorkRequest request) {
        return toWorkDetailResponse(studioService.updateWork(
                workId,
                toMetadata(request),
                request.status(),
                request.expectedVersion(),
                identityService.currentPrincipal()));
    }

    @DeleteMapping("/works/{workId}")
    @PreAuthorize("hasAuthority('studio:write')")
    public ResponseEntity<Void> deleteWork(@PathVariable long workId) {
        studioService.deleteWork(workId, identityService.currentPrincipal());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/works/{workId}/episodes")
    @PreAuthorize("hasAuthority('studio:write')")
    public ResponseEntity<EpisodeDetailResponse> createEpisode(
            @PathVariable long workId, @Valid @RequestBody CreateEpisodeRequest request) {
        StudioEpisodeDetailView episode = studioService.createEpisode(
                workId,
                request.title(),
                request.episodeNo(),
                request.expectedWorkVersion(),
                identityService.currentPrincipal());
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(ApiPaths.API_PATH + "/studio/episodes/{episodeId}")
                .buildAndExpand(episode.id())
                .toUri();
        return ResponseEntity.created(location).body(toEpisodeDetailResponse(episode));
    }

    @GetMapping("/works/{workId}/episodes")
    @PreAuthorize("hasAuthority('studio:read')")
    public PageResponse<EpisodeResponse> listEpisodes(
            @PathVariable long workId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                studioService.listEpisodes(workId, page, size, identityService.currentPrincipal()),
                StudioController::toEpisodeResponse);
    }

    @GetMapping("/episodes/{episodeId}")
    @PreAuthorize("hasAuthority('studio:read')")
    public EpisodeDetailResponse getEpisode(@PathVariable long episodeId) {
        return toEpisodeDetailResponse(
                studioService.getEpisode(episodeId, identityService.currentPrincipal()));
    }

    @GetMapping("/episodes/{episodeId}/stages/{stage}")
    @PreAuthorize("hasAuthority('studio:read')")
    public StageResponse getStage(@PathVariable long episodeId, @PathVariable String stage) {
        return toStageResponse(
                studioService.getStage(episodeId, stage, identityService.currentPrincipal()));
    }

    @PutMapping("/episodes/{episodeId}/stages/{stage}")
    @PreAuthorize("hasAuthority('studio:write')")
    public StageResponse saveStage(
            @PathVariable long episodeId,
            @PathVariable String stage,
            @Valid @RequestBody SaveStageRequest request) {
        return toStageResponse(studioService.saveStage(
                episodeId,
                stage,
                request.contentJson(),
                request.expectedRevision(),
                identityService.currentPrincipal()));
    }

    @PostMapping("/episodes/{episodeId}/advance")
    @PreAuthorize("hasAuthority('studio:write')")
    public EpisodeDetailResponse advanceEpisode(
            @PathVariable long episodeId, @Valid @RequestBody AdvanceEpisodeRequest request) {
        return toEpisodeDetailResponse(studioService.advanceEpisode(
                episodeId,
                request.stage(),
                request.status(),
                request.expectedWorkVersion(),
                identityService.currentPrincipal()));
    }

    private static StudioWorkMetadata toMetadata(CreateWorkRequest request) {
        return new StudioWorkMetadata(
                request.title(),
                request.description(),
                request.genre(),
                request.style(),
                request.aspectRatio(),
                request.scriptType(),
                request.creationMode());
    }

    private static StudioWorkMetadata toMetadata(UpdateWorkRequest request) {
        return new StudioWorkMetadata(
                request.title(),
                request.description(),
                request.genre(),
                request.style(),
                request.aspectRatio(),
                request.scriptType(),
                request.creationMode());
    }

    private static WorkResponse toWorkResponse(StudioWorkView work) {
        return new WorkResponse(
                work.id(),
                work.title(),
                work.description(),
                work.genre(),
                work.style(),
                work.aspectRatio(),
                work.scriptType(),
                work.creationMode(),
                work.status(),
                work.currentStep(),
                work.version(),
                work.createdAt(),
                work.updatedAt());
    }

    private static WorkDetailResponse toWorkDetailResponse(StudioWorkDetailView work) {
        return new WorkDetailResponse(
                work.id(),
                work.title(),
                work.description(),
                work.genre(),
                work.style(),
                work.aspectRatio(),
                work.scriptType(),
                work.creationMode(),
                work.status(),
                work.currentStep(),
                work.version(),
                work.createdAt(),
                work.updatedAt(),
                work.episodes().stream().map(StudioController::toEpisodeResponse).toList());
    }

    private static EpisodeResponse toEpisodeResponse(StudioEpisodeView episode) {
        return new EpisodeResponse(
                episode.id(),
                episode.workId(),
                episode.episodeNo(),
                episode.title(),
                episode.currentStep(),
                episode.status(),
                episode.version(),
                episode.createdAt(),
                episode.updatedAt());
    }

    private static EpisodeDetailResponse toEpisodeDetailResponse(StudioEpisodeDetailView episode) {
        return new EpisodeDetailResponse(
                episode.id(),
                episode.workId(),
                episode.episodeNo(),
                episode.title(),
                episode.currentStep(),
                episode.status(),
                episode.version(),
                episode.createdAt(),
                episode.updatedAt(),
                episode.stages().stream().map(StudioController::toStageSummaryResponse).toList());
    }

    private static StageSummaryResponse toStageSummaryResponse(StudioStageSummaryView stage) {
        return new StageSummaryResponse(stage.stage(), stage.revision(), stage.updatedAt());
    }

    private static StageResponse toStageResponse(StudioStageView stage) {
        return new StageResponse(
                stage.stage(), stage.contentJson(), stage.revision(), stage.updatedAt());
    }

    public record CreateWorkRequest(
            @NotBlank @Size(max = 200) String title,
            String description,
            @Size(max = 64) String genre,
            @Size(max = 128) String style,
            @Size(max = 16) String aspectRatio,
            @Size(max = 32) String scriptType,
            @Size(max = 32) String creationMode) {
    }

    public record UpdateWorkRequest(
            @NotBlank @Size(max = 200) String title,
            String description,
            @Size(max = 64) String genre,
            @Size(max = 128) String style,
            @Size(max = 16) String aspectRatio,
            @Size(max = 32) String scriptType,
            @Size(max = 32) String creationMode,
            String status,
            Long expectedVersion) {
    }

    public record CreateEpisodeRequest(
            @NotBlank @Size(max = 200) String title,
            @Min(1) Integer episodeNo,
            Long expectedWorkVersion) {
    }

    public record SaveStageRequest(@NotNull String contentJson, Long expectedRevision) {
    }

    public record AdvanceEpisodeRequest(String stage, String status, Long expectedWorkVersion) {
    }

    public record WorkResponse(
            long id,
            String title,
            String description,
            String genre,
            String style,
            String aspectRatio,
            String scriptType,
            String creationMode,
            String status,
            String currentStep,
            long version,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record WorkDetailResponse(
            long id,
            String title,
            String description,
            String genre,
            String style,
            String aspectRatio,
            String scriptType,
            String creationMode,
            String status,
            String currentStep,
            long version,
            Instant createdAt,
            Instant updatedAt,
            List<EpisodeResponse> episodes) {
    }

    public record EpisodeResponse(
            long id,
            long workId,
            int episodeNo,
            String title,
            String currentStep,
            String status,
            long version,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record EpisodeDetailResponse(
            long id,
            long workId,
            int episodeNo,
            String title,
            String currentStep,
            String status,
            long version,
            Instant createdAt,
            Instant updatedAt,
            List<StageSummaryResponse> stages) {
    }

    public record StageSummaryResponse(String stage, long revision, Instant updatedAt) {
    }

    public record StageResponse(String stage, String contentJson, long revision, Instant updatedAt) {
    }
}
