package com.righthand.apps.endpoint.project;

import com.righthand.canvas.service.ApplyOperationCommand;
import com.righthand.canvas.service.CanvasMutation;
import com.righthand.canvas.service.CanvasObjectContent;
import com.righthand.canvas.service.CanvasObjectView;
import com.righthand.canvas.service.CanvasService;
import com.righthand.canvas.service.ChangeFeed;
import com.righthand.canvas.service.MutationAction;
import com.righthand.canvas.service.OperationResult;
import com.righthand.canvas.service.WorkspaceLoad;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/workspaces")
public class WorkspaceController {
    private final CanvasService canvasService;
    private final IdentityService identityService;

    public WorkspaceController(CanvasService canvasService, IdentityService identityService) {
        this.canvasService = canvasService;
        this.identityService = identityService;
    }

    @GetMapping("/{workspaceId}")
    @PreAuthorize("hasAuthority('canvas:read')")
    public WorkspaceResponse get(@PathVariable long workspaceId) {
        WorkspaceLoad load = canvasService.load(workspaceId, identityService.currentPrincipal());
        return new WorkspaceResponse(
                load.workspaceId(),
                load.projectId(),
                load.title(),
                load.revision(),
                load.eventSeq(),
                load.objects().stream().map(WorkspaceController::toObjectResponse).toList());
    }

    @PostMapping("/{workspaceId}/operations")
    @PreAuthorize("hasAuthority('canvas:write')")
    public OperationResponse apply(
            @PathVariable long workspaceId,
            @Valid @RequestBody OperationRequest request) {
        List<CanvasMutation> mutations = request.mutations().stream()
                .map(WorkspaceController::toMutation)
                .toList();
        OperationResult result = canvasService.applyOperation(
                workspaceId,
                new ApplyOperationCommand(request.operationId(), mutations),
                identityService.currentPrincipal());
        return toOperationResponse(result);
    }

    @GetMapping("/{workspaceId}/changes")
    @PreAuthorize("hasAuthority('canvas:read')")
    public ChangeFeedResponse changes(
            @PathVariable long workspaceId,
            @RequestParam(defaultValue = "0") long afterSeq,
            @RequestParam(defaultValue = "100") int limit) {
        ChangeFeed feed = canvasService.changes(
                workspaceId, afterSeq, limit, identityService.currentPrincipal());
        return new ChangeFeedResponse(
                feed.items().stream().map(WorkspaceController::toOperationResponse).toList(),
                feed.lastEventSeq(),
                feed.hasMore());
    }

    private static CanvasMutation toMutation(MutationRequest request) {
        ObjectContentRequest source = request.content();
        CanvasObjectContent content = source == null
                ? null
                : new CanvasObjectContent(
                        source.title(),
                        source.text(),
                        source.prompt(),
                        source.assetId(),
                        source.x(),
                        source.y(),
                        source.width(),
                        source.height());
        return new CanvasMutation(request.action(), request.objectId(), request.objectType(), content);
    }

    private static CanvasObjectResponse toObjectResponse(CanvasObjectView view) {
        return new CanvasObjectResponse(
                view.objectId(),
                view.objectType(),
                view.title(),
                view.text(),
                view.prompt(),
                view.assetId(),
                view.x(),
                view.y(),
                view.width(),
                view.height(),
                view.version(),
                view.deleted());
    }

    private static OperationResponse toOperationResponse(OperationResult result) {
        return new OperationResponse(
                result.workspaceId(),
                result.revision(),
                result.eventSeq(),
                result.operationId(),
                result.objects().stream().map(WorkspaceController::toObjectResponse).toList());
    }

    public record OperationRequest(
            @NotBlank @Size(max = 128) String operationId,
            @NotEmpty @Size(max = 50) List<@Valid MutationRequest> mutations) {
    }

    public record MutationRequest(
            @NotNull MutationAction action,
            @NotBlank @Size(max = 128) String objectId,
            @Size(max = 32) String objectType,
            @Valid ObjectContentRequest content) {
    }

    public record ObjectContentRequest(
            @Size(max = 255) String title,
            String text,
            String prompt,
            Long assetId,
            @Digits(integer = 11, fraction = 3) BigDecimal x,
            @Digits(integer = 11, fraction = 3) BigDecimal y,
            @Digits(integer = 11, fraction = 3) BigDecimal width,
            @Digits(integer = 11, fraction = 3) BigDecimal height) {
    }

    public record WorkspaceResponse(
            long workspaceId,
            long projectId,
            String title,
            long revision,
            long eventSeq,
            List<CanvasObjectResponse> objects) {
    }

    public record CanvasObjectResponse(
            String objectId,
            String objectType,
            String title,
            String text,
            String prompt,
            Long assetId,
            BigDecimal x,
            BigDecimal y,
            BigDecimal width,
            BigDecimal height,
            long version,
            boolean deleted) {
    }

    public record OperationResponse(
            long workspaceId,
            long revision,
            long eventSeq,
            String operationId,
            List<CanvasObjectResponse> objects) {
    }

    public record ChangeFeedResponse(
            List<OperationResponse> items,
            long lastEventSeq,
            boolean hasMore) {
    }
}
