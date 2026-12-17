package com.righthand.apps.endpoint.content;

import com.righthand.mgt.service.content.MgtContentReviewService;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/content-reviews")
public class ContentReviewController {
    private final MgtContentReviewService reviewService;
    private final IdentityService identityService;

    public ContentReviewController(
            MgtContentReviewService reviewService, IdentityService identityService) {
        this.reviewService = reviewService;
        this.identityService = identityService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('studio:write')")
    @ResponseStatus(HttpStatus.CREATED)
    public MgtContentReviewController.ContentReviewResponse submit(
            @Valid @RequestBody SubmitReviewRequest request) {
        return MgtContentReviewController.toResponse(reviewService.submit(
                request.targetType(), request.targetId(), request.note(),
                identityService.currentPrincipal()));
    }

    @GetMapping("/mine")
    @PreAuthorize("hasAuthority('studio:read')")
    public PageResponse<MgtContentReviewController.ContentReviewResponse> listMine(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                reviewService.listMine(identityService.currentPrincipal().id(), page, size),
                MgtContentReviewController::toResponse);
    }

    public record SubmitReviewRequest(
            @NotBlank @Size(max = 32) String targetType,
            @Min(1) long targetId,
            @Size(max = 1000) String note) {
    }
}
