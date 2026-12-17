package com.righthand.apps.endpoint.asset;

import com.righthand.asset.service.style.AssetStyleAnalysisService;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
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
@RequestMapping(ApiPaths.API_PATH + "/asset-style-analysis")
public class AssetStyleAnalysisController {
    private final AssetStyleAnalysisService styleAnalysisService;
    private final IdentityService identityService;

    public AssetStyleAnalysisController(
            AssetStyleAnalysisService styleAnalysisService, IdentityService identityService) {
        this.styleAnalysisService = styleAnalysisService;
        this.identityService = identityService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('asset:style:analyze')")
    public ResponseEntity<AssetStyleAnalysisService.StyleAnalysisView> submit(
            @Valid @RequestBody SubmitStyleAnalysisRequest request) {
        AssetStyleAnalysisService.StyleAnalysisView created = styleAnalysisService.submit(
                identityService.currentPrincipal(),
                new AssetStyleAnalysisService.SubmitStyleAnalysisCommand(
                        request.imageUrl(), request.requestId()));
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(ApiPaths.API_PATH + "/asset-style-analysis/{analysisId}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/active")
    @PreAuthorize("hasAuthority('asset:style:analyze')")
    public ActiveStyleAnalysisResponse active() {
        var analysis = styleAnalysisService.active(identityService.currentPrincipal());
        return new ActiveStyleAnalysisResponse(analysis.isPresent(), analysis.orElse(null));
    }

    @GetMapping("/{analysisId}")
    @PreAuthorize("hasAuthority('asset:style:analyze')")
    public AssetStyleAnalysisService.StyleAnalysisView status(@PathVariable long analysisId) {
        return styleAnalysisService.status(analysisId, identityService.currentPrincipal());
    }

    @GetMapping
    @PreAuthorize("hasAuthority('asset:style:analyze')")
    public PageResponse<AssetStyleAnalysisService.StyleAnalysisView> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                styleAnalysisService.list(identityService.currentPrincipal(), page, size),
                view -> view);
    }

    public record SubmitStyleAnalysisRequest(
            @NotBlank @Size(max = 1024) String imageUrl,
            @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{1,64}") String requestId) {
    }

    public record ActiveStyleAnalysisResponse(
            boolean active, AssetStyleAnalysisService.StyleAnalysisView analysis) {
    }
}
