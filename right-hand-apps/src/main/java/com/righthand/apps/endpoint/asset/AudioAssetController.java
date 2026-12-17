package com.righthand.apps.endpoint.asset;

import com.righthand.asset.service.audio.AssetAudioService;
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
@RequestMapping(ApiPaths.API_PATH + "/audio-assets")
public class AudioAssetController {
    private final AssetAudioService audioService;
    private final IdentityService identityService;

    public AudioAssetController(AssetAudioService audioService, IdentityService identityService) {
        this.audioService = audioService;
        this.identityService = identityService;
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('asset:audio:write')")
    public ResponseEntity<AssetAudioService.AudioAssetView> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) String title,
            @RequestParam(required = false) Long projectId,
            @RequestParam(required = false) Long episodeId,
            @RequestParam(required = false) Long durationMs,
            @RequestParam(required = false) String voiceName,
            @RequestParam(required = false) String emotion) throws IOException {
        AssetAudioService.AudioAssetView created = audioService.upload(
                identityService.currentPrincipal(),
                new AssetAudioService.UploadAudioCommand(
                        title,
                        file.getOriginalFilename(),
                        file.getContentType(),
                        file.getBytes(),
                        projectId,
                        episodeId,
                        durationMs,
                        voiceName,
                        emotion));
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(ApiPaths.API_PATH + "/audio-assets/{audioId}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @PreAuthorize("hasAuthority('asset:audio:read')")
    public PageResponse<AssetAudioService.AudioAssetView> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Long projectId,
            @RequestParam(required = false) Long episodeId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String voiceName,
            @RequestParam(required = false) String emotion) {
        return PageResponse.from(
                audioService.list(
                        identityService.currentPrincipal(),
                        page,
                        size,
                        projectId,
                        episodeId,
                        keyword,
                        voiceName,
                        emotion),
                view -> view);
    }

    @GetMapping("/{audioId}")
    @PreAuthorize("hasAuthority('asset:audio:read')")
    public AssetAudioService.AudioAssetView get(@PathVariable long audioId) {
        return audioService.get(audioId, identityService.currentPrincipal());
    }

    @PatchMapping("/{audioId}")
    @PreAuthorize("hasAuthority('asset:audio:write')")
    public AssetAudioService.AudioAssetView rename(
            @PathVariable long audioId, @Valid @RequestBody RenameAudioRequest request) {
        return audioService.rename(audioId, identityService.currentPrincipal(), request.title());
    }

    @DeleteMapping("/{audioId}")
    @PreAuthorize("hasAuthority('asset:audio:write')")
    public ResponseEntity<Void> delete(@PathVariable long audioId) {
        audioService.delete(audioId, identityService.currentPrincipal());
        return ResponseEntity.noContent().build();
    }

    public record RenameAudioRequest(@NotBlank @Size(max = 200) String title) {
    }
}
