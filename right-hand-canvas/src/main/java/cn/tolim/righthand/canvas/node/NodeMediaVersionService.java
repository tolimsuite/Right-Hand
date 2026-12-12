package cn.tolim.righthand.canvas.node;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.NodeMediaVersion;
import cn.tolim.righthand.domain.canvas.NodeMediaVersionRepository;

import java.time.Clock;
import cn.tolim.righthand.canvas.error.CanvasErrorCode;

public final class NodeMediaVersionService {

    public static final int RETAINED_VERSIONS = 30;

    private final CanvasRepository canvasRepository;
    private final NodeMediaVersionRepository versionRepository;
    private final Clock clock;

    public NodeMediaVersionService(CanvasRepository canvasRepository, NodeMediaVersionRepository versionRepository,
                                   Clock clock) {
        this.canvasRepository = Validate.notNull(canvasRepository, "canvasRepository");
        this.versionRepository = Validate.notNull(versionRepository, "versionRepository");
        this.clock = Validate.notNull(clock, "clock");
    }

    public NodeMediaVersion record(Id canvasId, Id nodeId, Id assetId, String mediaType, String createdBy) {
        requireCanvas(canvasId);
        Validate.notNull(nodeId, "nodeId");
        int version = versionRepository.maxVersion(canvasId, nodeId) + 1;
        NodeMediaVersion recorded = new NodeMediaVersion(Id.generate(), canvasId, nodeId, assetId, mediaType,
                version, createdBy, clock.instant());
        versionRepository.save(recorded);
        versionRepository.pruneBelow(canvasId, nodeId, version - RETAINED_VERSIONS + 1);
        return recorded;
    }

    public PageResponse<NodeMediaVersion> list(Id canvasId, Id nodeId, PageRequest page) {
        requireCanvas(canvasId);
        Validate.notNull(nodeId, "nodeId");
        Validate.notNull(page, "page");
        return PageResponse.of(
                versionRepository.findByNode(canvasId, nodeId, page.size(), (int) page.offset()),
                versionRepository.countByNode(canvasId, nodeId), page);
    }

    private void requireCanvas(Id canvasId) {
        Validate.notNull(canvasId, "canvasId");
        canvasRepository.findById(canvasId)
                .orElseThrow(() -> new BizException(CanvasErrorCode.CANVAS_NOT_FOUND, canvasId.value()));
    }
}
