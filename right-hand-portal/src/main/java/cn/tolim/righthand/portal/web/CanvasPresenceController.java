package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.collaboration.CanvasPresenceService;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.CanvasCursor;
import cn.tolim.righthand.domain.canvas.CanvasParticipantUpdate;
import cn.tolim.righthand.request.dto.PresenceListView;
import cn.tolim.righthand.request.dto.PresenceUpdateRequest;
import cn.tolim.righthand.request.dto.PresenceView;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import cn.tolim.righthand.request.web.ApiRoutes;

@RestController
@RequestMapping(ApiRoutes.CANVASES + "/{canvasId}/presence")
public class CanvasPresenceController {

    private final CanvasPresenceService presenceService;

    public CanvasPresenceController(CanvasPresenceService presenceService) {
        this.presenceService = Validate.notNull(presenceService, "presenceService");
    }

    @Operation(summary = "上报协作在线心跳")
    @PostMapping
    public PresenceView heartbeat(@PathVariable("canvasId") String canvasId,
                                  @Valid @RequestBody PresenceUpdateRequest request) {
        return PresenceView.of(presenceService.heartbeat(Id.of(canvasId), toUpdate(request)));
    }

    @Operation(summary = "查询在线参与者列表")
    @GetMapping
    public PresenceListView list(@PathVariable("canvasId") String canvasId) {
        return new PresenceListView(presenceService.active(Id.of(canvasId)).stream()
                .map(PresenceView::of)
                .toList());
    }

    private static CanvasParticipantUpdate toUpdate(PresenceUpdateRequest request) {
        List<Id> selectedNodeIds = request.selectedNodeIds() == null
                ? List.of()
                : request.selectedNodeIds().stream().map(Id::of).toList();
        CanvasCursor cursor = request.cursor() == null
                ? null
                : new CanvasCursor(request.cursor().x(), request.cursor().y());
        return new CanvasParticipantUpdate(request.participantId(), request.displayName(), cursor,
                selectedNodeIds);
    }
}
