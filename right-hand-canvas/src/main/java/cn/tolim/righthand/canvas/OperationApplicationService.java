// Ported from open-ai-canvas (MIT), backend/internal/canvas/operations.go
package cn.tolim.righthand.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.domain.canvas.CanvasOperationApplier;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.CanvasSnapshotRepository;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.canvas.OperationLogRepository;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class OperationApplicationService implements CanvasOperationApplier {

    private final CanvasRepository canvasRepository;
    private final OperationLogRepository operationLogRepository;
    private final CanvasSnapshotRepository snapshotRepository;
    private final SnapshotCadence snapshotCadence;
    private final SnapshotHasher snapshotHasher = new SnapshotHasher();
    private final OperationBatchValidator batchValidator = new OperationBatchValidator(snapshotHasher);

    public OperationApplicationService(CanvasRepository canvasRepository,
                                       OperationLogRepository operationLogRepository,
                                       CanvasSnapshotRepository snapshotRepository) {
        this(canvasRepository, operationLogRepository, snapshotRepository, SnapshotCadence.DEFAULT_INTERVAL);
    }

    OperationApplicationService(CanvasRepository canvasRepository,
                                OperationLogRepository operationLogRepository,
                                CanvasSnapshotRepository snapshotRepository,
                                Duration snapshotInterval) {
        this.canvasRepository = Validate.notNull(canvasRepository, "canvasRepository");
        this.operationLogRepository = Validate.notNull(operationLogRepository, "operationLogRepository");
        this.snapshotRepository = Validate.notNull(snapshotRepository, "snapshotRepository");
        this.snapshotCadence = new SnapshotCadence(snapshotInterval);
    }

    @Override
    public void apply(List<Operation> operations) {
        batchValidator.requireUniformBatch(operations);
        Id canvasId = operations.getFirst().target().canvasId();
        if (isFullyReplayed(canvasId, operations)) {
            return;
        }
        Canvas canvas = canvasRepository.findById(canvasId)
                .orElseThrow(() -> new BizException(CanvasErrorCode.CANVAS_NOT_FOUND, canvasId.value()));
        long operationVersion = operations.getFirst().canvasVersion();
        batchValidator.verifyVersion(canvas, operationVersion);
        for (Operation operation : operations) {
            batchValidator.verifyPreconditions(operation, canvas);
        }
        List<CanvasNode> nodes = new ArrayList<>(canvas.nodes());
        List<CanvasEdge> edges = new ArrayList<>(canvas.edges());
        for (Operation operation : operations) {
            batchValidator.applyOperation(operation, nodes, edges);
        }
        Canvas updated = new Canvas(canvasId, canvas.version() + 1, nodes, edges);
        snapshotIfStale(canvas, updated);
        canvasRepository.save(updated, canvas.version());
        for (Operation operation : operations) {
            operationLogRepository.markApplied(canvasId, operation.idempotencyKey(), operation.operationId());
        }
    }

    private boolean isFullyReplayed(Id canvasId, List<Operation> operations) {
        List<Operation> pending = operations.stream()
                .filter(operation -> !operationLogRepository.isApplied(canvasId, operation.idempotencyKey()))
                .toList();
        Validate.isTrue(pending.isEmpty() || pending.size() == operations.size(),
                CanvasErrorCode.INVALID_OPERATION_BATCH, "idempotencyKey");
        return pending.isEmpty();
    }

    private void snapshotIfStale(Canvas canvas, Canvas updated) {
        Instant now = Instant.now();
        boolean contentChanged = !snapshotHasher.hash(canvas).equals(snapshotHasher.hash(updated));
        Optional<Canvas> latestSnapshot = snapshotRepository.recent(canvas.id(), 1).stream().findFirst();
        Optional<Instant> latestTakenAt = snapshotRepository.latestTakenAt(canvas.id());
        if (snapshotCadence.shouldCapture(contentChanged, canvas.version(), latestSnapshot, latestTakenAt, now)) {
            snapshotRepository.save(canvas, now);
            snapshotRepository.prune(canvas.id(), CanvasSnapshotRepository.HISTORY_LIMIT);
        }
    }
}
