// Ported from open-ai-canvas (MIT), backend/internal/canvas/operations.go
package cn.tolim.righthand.canvas.operation;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.ApplyResult;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasDocumentRepository;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasEditLeaseRepository;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.domain.canvas.CanvasOperationApplier;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.CanvasSnapshotRepository;
import cn.tolim.righthand.domain.canvas.LeaseRecord;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.canvas.OperationLogRepository;
import cn.tolim.righthand.domain.canvas.OperationReceipt;
import cn.tolim.righthand.domain.canvas.SystemActor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import cn.tolim.righthand.canvas.snapshot.SnapshotHasher;
import cn.tolim.righthand.canvas.error.CanvasErrorCode;

public final class OperationApplicationService implements CanvasOperationApplier {

    static final int DEFAULT_SNAPSHOT_HISTORY_LIMIT = CanvasSnapshotRepository.HISTORY_LIMIT;

    private static final String DOCUMENT_OPERATION = "canvas.update";

    private final CanvasRepository canvasRepository;
    private final CanvasDocumentRepository documentRepository;
    private final OperationLogRepository operationLogRepository;
    private final CanvasSnapshotRepository snapshotRepository;
    private final CanvasEditLeaseRepository leaseRepository;
    private final SnapshotCadence snapshotCadence;
    private final int snapshotHistoryLimit;
    private final SnapshotHasher snapshotHasher = new SnapshotHasher();
    private final OperationDigest operationDigest = new OperationDigest();
    private final OperationBatchValidator batchValidator = new OperationBatchValidator(snapshotHasher);
    private TransactionOperations transactions;

    public OperationApplicationService(CanvasRepository canvasRepository,
                                       CanvasDocumentRepository documentRepository,
                                       OperationLogRepository operationLogRepository,
                                       CanvasSnapshotRepository snapshotRepository,
                                       CanvasEditLeaseRepository leaseRepository) {
        this(canvasRepository, documentRepository, operationLogRepository, snapshotRepository, leaseRepository,
                SnapshotCadence.DEFAULT_INTERVAL, DEFAULT_SNAPSHOT_HISTORY_LIMIT);
    }

    OperationApplicationService(CanvasRepository canvasRepository,
                                CanvasDocumentRepository documentRepository,
                                OperationLogRepository operationLogRepository,
                                CanvasSnapshotRepository snapshotRepository,
                                CanvasEditLeaseRepository leaseRepository,
                                Duration snapshotInterval) {
        this(canvasRepository, documentRepository, operationLogRepository, snapshotRepository, leaseRepository,
                snapshotInterval, DEFAULT_SNAPSHOT_HISTORY_LIMIT);
    }

    OperationApplicationService(CanvasRepository canvasRepository,
                                CanvasDocumentRepository documentRepository,
                                OperationLogRepository operationLogRepository,
                                CanvasSnapshotRepository snapshotRepository,
                                CanvasEditLeaseRepository leaseRepository,
                                Duration snapshotInterval,
                                int snapshotHistoryLimit) {
        this.canvasRepository = Validate.notNull(canvasRepository, "canvasRepository");
        this.documentRepository = Validate.notNull(documentRepository, "documentRepository");
        this.operationLogRepository = Validate.notNull(operationLogRepository, "operationLogRepository");
        this.snapshotRepository = Validate.notNull(snapshotRepository, "snapshotRepository");
        this.leaseRepository = Validate.notNull(leaseRepository, "leaseRepository");
        this.snapshotCadence = new SnapshotCadence(snapshotInterval);
        this.snapshotHistoryLimit = Validate.range(snapshotHistoryLimit, "snapshotHistoryLimit", 1,
                Integer.MAX_VALUE);
    }

    @Autowired
    public void useTransactions(PlatformTransactionManager transactionManager) {
        this.transactions = new TransactionTemplate(Validate.notNull(transactionManager, "transactionManager"));
    }

    @Override
    public ApplyResult apply(List<Operation> operations) {
        return apply(operations, SystemActor.TASK_WORKER);
    }

    @Override
    public ApplyResult apply(List<Operation> operations, String editor) {
        batchValidator.requireUniformBatch(operations);
        Id canvasId = operations.getFirst().target().canvasId();
        Optional<ApplyResult> replay = replay(canvasId, operations);
        if (replay.isPresent()) {
            return replay.get();
        }
        String actor = editor == null ? SystemActor.TASK_WORKER : editor;
        // The canvas, its document and the receipts commit together so a crash cannot leave an applied batch unrecorded.
        return transactions().execute(status -> applyBatch(canvasId, operations, actor));
    }

    private ApplyResult applyBatch(Id canvasId, List<Operation> operations, String actor) {
        Canvas canvas = canvasRepository.findById(canvasId)
                .orElseThrow(() -> new BizException(CanvasErrorCode.CANVAS_NOT_FOUND, canvasId.value()));
        long operationVersion = operations.getFirst().canvasVersion();
        batchValidator.verifyVersion(canvas, operationVersion);
        requireHeldLeases(operations, actor);
        for (Operation operation : operations) {
            batchValidator.verifyPreconditions(operation, canvas);
        }
        List<CanvasNode> nodes = new ArrayList<>(canvas.nodes());
        List<CanvasEdge> edges = new ArrayList<>(canvas.edges());
        for (Operation operation : operations) {
            batchValidator.applyOperation(operation, nodes, edges);
        }
        Optional<CanvasDocument> document = applyDocumentOperations(canvasId, operations);
        Canvas updated = new Canvas(canvasId, canvas.version() + 1, nodes, edges);
        snapshotIfStale(canvas, updated);
        canvasRepository.save(updated, canvas.version());
        document.ifPresent(changed -> documentRepository.save(canvasId, changed, updated.version()));
        Instant appliedAt = Instant.now();
        List<OperationReceipt> receipts = new ArrayList<>(operations.size());
        for (Operation operation : operations) {
            OperationReceipt receipt = receipt(canvasId, operation, updated.version(), appliedAt);
            operationLogRepository.markApplied(receipt);
            receipts.add(receipt);
        }
        return new ApplyResult(false, receipts);
    }

    private TransactionOperations transactions() {
        if (transactions == null) {
            throw new IllegalStateException("OperationApplicationService requires a PlatformTransactionManager");
        }
        return transactions;
    }

    private Optional<ApplyResult> replay(Id canvasId, List<Operation> operations) {
        List<Optional<OperationReceipt>> found = operations.stream()
                .map(operation -> operationLogRepository.findReceipt(canvasId, operation.idempotencyKey()))
                .toList();
        long recorded = found.stream().filter(Optional::isPresent).count();
        if (recorded == 0) {
            return Optional.empty();
        }
        Validate.isTrue(recorded == operations.size(), CanvasErrorCode.INVALID_OPERATION_BATCH, "idempotencyKey");
        List<OperationReceipt> receipts = new ArrayList<>(operations.size());
        for (int index = 0; index < operations.size(); index++) {
            OperationReceipt receipt = found.get(index).orElseThrow();
            Validate.isTrue(receipt.digest().equals(operationDigest.digest(operations.get(index))),
                    CanvasErrorCode.PRECONDITION_FAILED, "idempotencyKey");
            receipts.add(receipt);
        }
        return Optional.of(new ApplyResult(true, receipts));
    }

    private Optional<CanvasDocument> applyDocumentOperations(Id canvasId, List<Operation> operations) {
        List<Operation> documentOperations = operations.stream()
                .filter(operation -> DOCUMENT_OPERATION.equals(operation.type()))
                .toList();
        if (documentOperations.isEmpty()) {
            return Optional.empty();
        }
        CanvasDocument document = documentRepository.findByCanvasId(canvasId).orElseGet(CanvasDocument::empty);
        CanvasDocument patched = document;
        for (Operation operation : documentOperations) {
            patched = batchValidator.applyDocumentUpdate(operation, patched);
        }
        return Optional.of(patched);
    }

    private OperationReceipt receipt(Id canvasId, Operation operation, long canvasVersion, Instant appliedAt) {
        return new OperationReceipt(canvasId, operation.idempotencyKey(), operation.operationId(),
                operationDigest.digest(operation), Map.of("canvasVersion", canvasVersion),
                operation.canvasVersion(), appliedAt);
    }

    private void requireHeldLeases(List<Operation> operations, String editor) {
        if (SystemActor.isSystemActor(editor)) {
            return;
        }
        Instant now = Instant.now();
        for (Operation operation : operations) {
            Id elementId = operation.target().elementId();
            if (elementId == null) {
                continue;
            }
            Optional<LeaseRecord> lease = leaseRepository.find(operation.target().canvasId(), elementId);
            if (lease.isPresent() && lease.get().activeAt(now) && !lease.get().holder().equals(editor)) {
                throw new BizException(CanvasErrorCode.LEASE_HELD_BY_OTHER, elementId.value(), lease.get().holder());
            }
        }
    }

    private void snapshotIfStale(Canvas canvas, Canvas updated) {
        Instant now = Instant.now();
        boolean contentChanged = !snapshotHasher.hash(canvas).equals(snapshotHasher.hash(updated));
        Optional<Canvas> latestSnapshot = snapshotRepository.recent(canvas.id(), 1).stream().findFirst();
        Optional<Instant> latestTakenAt = snapshotRepository.latestTakenAt(canvas.id());
        if (snapshotCadence.shouldCapture(contentChanged, canvas.version(), latestSnapshot, latestTakenAt, now)) {
            CanvasDocument document = documentRepository.findByCanvasId(canvas.id()).orElseGet(CanvasDocument::empty);
            snapshotRepository.save(canvas, document, now);
            snapshotRepository.prune(canvas.id(), snapshotHistoryLimit);
        }
    }
}
