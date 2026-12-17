package com.righthand.apps.endpoint.assistant.source;

import com.righthand.assistant.service.source.AssistantSourceImportService;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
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

@RestController
@RequestMapping(ApiPaths.API_PATH + "/assistant")
public class AssistantSourceImportController {
    private final AssistantSourceImportService sourceImportService;
    private final IdentityService identityService;

    public AssistantSourceImportController(
            AssistantSourceImportService sourceImportService, IdentityService identityService) {
        this.sourceImportService = sourceImportService;
        this.identityService = identityService;
    }

    @PostMapping("/sessions/{sessionId}/source-imports")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantSourceImportService.SourceImportDetailView upload(
            @PathVariable long sessionId, @Valid @RequestBody UploadRequest request) {
        return sourceImportService.upload(
                sessionId,
                request.clientRequestId(),
                request.filename(),
                request.contentType(),
                request.title(),
                request.content(),
                identityService.currentPrincipal());
    }

    @GetMapping("/sessions/{sessionId}/source-imports")
    @PreAuthorize("hasAuthority('assistant:read')")
    public PageResponse<AssistantSourceImportService.SourceImportView> page(
            @PathVariable long sessionId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                sourceImportService.page(
                        sessionId, page, size, identityService.currentPrincipal()),
                Function.identity());
    }

    @GetMapping("/source-imports/{importId}")
    @PreAuthorize("hasAuthority('assistant:read')")
    public AssistantSourceImportService.SourceImportDetailView detail(@PathVariable long importId) {
        return sourceImportService.detail(importId, identityService.currentPrincipal());
    }

    @GetMapping("/source-imports/{importId}/command")
    @PreAuthorize("hasAuthority('assistant:read')")
    public AssistantSourceImportService.SourceImportCommandView command(@PathVariable long importId) {
        return sourceImportService.command(importId, identityService.currentPrincipal());
    }

    @GetMapping("/source-imports/{importId}/content")
    @PreAuthorize("hasAuthority('assistant:read')")
    public PageResponse<AssistantSourceImportService.PartView> content(
            @PathVariable long importId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                sourceImportService.content(
                        importId, page, size, identityService.currentPrincipal()),
                Function.identity());
    }

    @PostMapping("/source-imports/{importId}/advance")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantSourceImportService.SourceImportDetailView advance(
            @PathVariable long importId, @Valid @RequestBody AdvanceRequest request) {
        return sourceImportService.advance(
                importId,
                request.expectedRevision(),
                request.maxParts(),
                identityService.currentPrincipal());
    }

    @PostMapping("/source-imports/{importId}/cancel")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantSourceImportService.SourceImportDetailView cancel(
            @PathVariable long importId, @Valid @RequestBody CancelRequest request) {
        return sourceImportService.cancel(
                importId, request.expectedRevision(), identityService.currentPrincipal());
    }

    public record UploadRequest(
            @NotBlank @Size(max = 128) String clientRequestId,
            @NotBlank @Size(max = 255) String filename,
            @Size(max = 128) String contentType,
            @Size(max = 255) String title,
            @NotBlank @Size(max = 500000) String content) {
    }

    public record AdvanceRequest(@Min(0) Long expectedRevision, @Min(1) @Max(100) Integer maxParts) {
    }

    public record CancelRequest(@Min(0) Long expectedRevision) {
    }
}
