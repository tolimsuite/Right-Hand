package com.righthand.apps.endpoint.asset;

import com.righthand.asset.service.audio.AssetReferenceAudioService;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.net.URI;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/reference-audios")
public class ReferenceAudioController {
    private final AssetReferenceAudioService referenceAudioService;
    private final IdentityService identityService;

    public ReferenceAudioController(
            AssetReferenceAudioService referenceAudioService, IdentityService identityService) {
        this.referenceAudioService = referenceAudioService;
        this.identityService = identityService;
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('asset:reference-audio:write')")
    public ResponseEntity<AssetReferenceAudioService.ReferenceAudioView> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) String audioName,
            @RequestParam(required = false) Long projectId,
            @RequestParam(required = false) Long episodeId,
            @RequestParam(required = false) Long durationMs) throws IOException {
        AssetReferenceAudioService.ReferenceAudioView created = referenceAudioService.upload(
                identityService.currentPrincipal(),
                new AssetReferenceAudioService.UploadReferenceAudioCommand(
                        audioName,
                        file.getOriginalFilename(),
                        file.getContentType(),
                        file.getBytes(),
                        projectId,
                        episodeId,
                        durationMs));
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(ApiPaths.API_PATH + "/reference-audios/{referenceId}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @PreAuthorize("hasAuthority('asset:reference-audio:read')")
    public PageResponse<AssetReferenceAudioService.ReferenceAudioView> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Long projectId,
            @RequestParam(required = false) Long episodeId,
            @RequestParam(required = false) String keyword) {
        return PageResponse.from(
                referenceAudioService.list(
                        identityService.currentPrincipal(), page, size, projectId, episodeId, keyword),
                view -> view);
    }

    @GetMapping("/{referenceId}")
    @PreAuthorize("hasAuthority('asset:reference-audio:read')")
    public AssetReferenceAudioService.ReferenceAudioView get(@PathVariable long referenceId) {
        return referenceAudioService.get(referenceId, identityService.currentPrincipal());
    }

    @PatchMapping("/{referenceId}")
    @PreAuthorize("hasAuthority('asset:reference-audio:write')")
    public AssetReferenceAudioService.ReferenceAudioView rename(
            @PathVariable long referenceId,
            @Valid @RequestBody RenameReferenceAudioRequest request) {
        return referenceAudioService.rename(
                referenceId, identityService.currentPrincipal(), request.audioName());
    }

    @DeleteMapping("/{referenceId}")
    @PreAuthorize("hasAuthority('asset:reference-audio:write')")
    public ResponseEntity<Void> delete(@PathVariable long referenceId) {
        referenceAudioService.delete(referenceId, identityService.currentPrincipal());
        return ResponseEntity.noContent().build();
    }

    public record RenameReferenceAudioRequest(@NotBlank @Size(max = 128) String audioName) {
    }
}
