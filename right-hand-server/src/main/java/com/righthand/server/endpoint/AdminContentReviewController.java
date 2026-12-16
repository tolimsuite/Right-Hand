package com.righthand.server.endpoint;

import com.righthand.admin.service.AdminContentReviewService;
import com.righthand.identity.service.IdentityService;
import com.righthand.server.api.ApiPaths;
import com.righthand.server.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/admin/content-reviews")
public class AdminContentReviewController {
    private final AdminContentReviewService reviewService;
    private final IdentityService identityService;

    public AdminContentReviewController(
            AdminContentReviewService reviewService, IdentityService identityService) {
        this.reviewService = reviewService;
        this.identityService = identityService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('admin:manage')")
    public PageResponse<ContentReviewResponse> list(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(reviewService.list(status, page, size), AdminContentReviewController::toResponse);
    }

    @GetMapping("/{reviewId}")
    @PreAuthorize("hasAuthority('admin:manage')")
    public ContentReviewResponse get(@PathVariable long reviewId) {
        return toResponse(reviewService.get(reviewId));
    }

    @PostMapping("/{reviewId}/decision")
    @PreAuthorize("hasAuthority('admin:manage')")
    public ContentReviewResponse decide(
            @PathVariable long reviewId, @Valid @RequestBody DecisionRequest request) {
        return toResponse(reviewService.decide(
                reviewId, request.decision(), request.decisionNote(),
                identityService.currentPrincipal().id()));
    }

    static ContentReviewResponse toResponse(AdminContentReviewService.ContentReviewView view) {
        return new ContentReviewResponse(
                view.id(), view.targetType(), view.targetId(), view.ownerUserId(), view.status(),
                view.note(), view.decisionNote(), view.reviewerUserId(),
                view.submittedAt(), view.reviewedAt(), view.updatedAt());
    }

    public record DecisionRequest(
            @NotBlank @Size(max = 32) String decision,
            @Size(max = 1000) String decisionNote) {
    }

    public record ContentReviewResponse(
            Long id, String targetType, long targetId, long ownerUserId, String status, String note,
            String decisionNote, Long reviewerUserId, Instant submittedAt, Instant reviewedAt, Instant updatedAt) {
    }
}
