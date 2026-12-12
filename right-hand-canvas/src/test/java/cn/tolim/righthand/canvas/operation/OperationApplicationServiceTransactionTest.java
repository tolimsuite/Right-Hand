package cn.tolim.righthand.canvas.operation;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.web.MutationId;
import cn.tolim.righthand.domain.canvas.ApplyResult;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasDocumentRepository;
import cn.tolim.righthand.domain.canvas.CanvasEditLeaseRepository;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.CanvasSnapshot;
import cn.tolim.righthand.domain.canvas.CanvasSnapshotMeta;
import cn.tolim.righthand.domain.canvas.CanvasSnapshotRepository;
import cn.tolim.righthand.domain.canvas.LeaseRecord;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.canvas.OperationLogRepository;
import cn.tolim.righthand.domain.canvas.OperationReceipt;
import cn.tolim.righthand.domain.canvas.OperationTarget;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OperationApplicationServiceTransactionTest {

    private static final long VERSION = 3;

    private final Id canvasId = Id.generate();
    private final Id firstNodeId = Id.generate();
    private final Id secondNodeId = Id.generate();
    private final RecordingTransactionManager transactionManager = new RecordingTransactionManager();
    private final TransactionalCanvasRepository canvasRepository = new TransactionalCanvasRepository();
    private final TransactionalDocumentRepository documentRepository = new TransactionalDocumentRepository();
    private final TransactionalOperationLogRepository operationLogRepository = new TransactionalOperationLogRepository();
    private final TransactionalSnapshotRepository snapshotRepository = new TransactionalSnapshotRepository();
    private final OperationApplicationService service = service();

    private OperationApplicationService service() {
        OperationApplicationService created = new OperationApplicationService(
                canvasRepository, documentRepository, operationLogRepository, snapshotRepository,
                new NoLeaseRepository());
        created.useTransactions(transactionManager);
        return created;
    }

    @Test
    void commitsTheCanvasDocumentAndReceiptsInOneTransaction() {
        canvasRepository.canvases.put(canvasId, canvas());
        documentRepository.documents.put(canvasId, new CanvasDocument("Draft", Map.of("x", 0, "y", 0, "zoom", 1)));

        ApplyResult result = service.apply(batch());

        assertEquals(1, transactionManager.committed());
        assertEquals(0, transactionManager.rolledBack());
        assertEquals(VERSION + 1, canvasRepository.canvases.get(canvasId).version());
        assertEquals("Final", documentRepository.documents.get(canvasId).title());
        assertEquals(3, operationLogRepository.receipts.size());
        assertEquals(1, snapshotRepository.saved.size());
        assertEquals(3, result.receipts().size());
    }

    @Test
    void rollsBackTheCanvasDocumentSnapshotAndReceiptsWhenTheLastWriteFails() {
        canvasRepository.canvases.put(canvasId, canvas());
        documentRepository.documents.put(canvasId, new CanvasDocument("Draft", Map.of("x", 0, "y", 0, "zoom", 1)));
        // The second receipt write is where a process crash would land after the canvas was already saved.
        operationLogRepository.failOnMark(2);

        assertThrows(BizException.class, () -> service.apply(batch()));

        assertEquals(0, transactionManager.committed());
        assertEquals(1, transactionManager.rolledBack());
        assertEquals(VERSION, canvasRepository.canvases.get(canvasId).version());
        assertEquals("Draft", documentRepository.documents.get(canvasId).title());
        assertTrue(operationLogRepository.receipts.isEmpty());
        assertTrue(snapshotRepository.saved.isEmpty());
    }

    @Test
    void requiresATransactionManagerBeforeApplying() {
        OperationApplicationService unwired = new OperationApplicationService(
                canvasRepository, documentRepository, operationLogRepository, snapshotRepository,
                new NoLeaseRepository());
        canvasRepository.canvases.put(canvasId, canvas());

        assertThrows(IllegalStateException.class, () -> unwired.apply(batch()));
    }

    private List<Operation> batch() {
        return List.of(
                operation("element.move", firstNodeId, "idem-tx-0001"),
                operation("element.update", secondNodeId, "idem-tx-0002"),
                new Operation(Id.generate(), Id.generate(), "canvas.update", new OperationTarget(canvasId, null),
                        Map.of("patch", Map.of("title", "Final"), "before", Map.of("title", "Draft")),
                        null, MutationId.of("idem-tx-0003"), VERSION));
    }

    private Operation operation(String type, Id nodeId, String key) {
        return new Operation(Id.generate(), Id.generate(), type, new OperationTarget(canvasId, nodeId),
                Map.of("x", 1, "y", 2), null, MutationId.of(key), VERSION);
    }

    private Canvas canvas() {
        CanvasNode first = new CanvasNode(firstNodeId, "text", 10, 20, 120, 40, Map.of("content", "hello"));
        CanvasNode second = new CanvasNode(secondNodeId, "image", 30, 40, 80, 90, Map.of("src", "a.png"));
        return new Canvas(canvasId, VERSION, List.of(first, second), List.of());
    }

    private abstract static class TransactionalStore {

        boolean inTransaction() {
            return TransactionSynchronizationManager.isSynchronizationActive();
        }

        void onRollback(Runnable restore) {
            if (!inTransaction() || TransactionSynchronizationManager.hasResource(this)) {
                return;
            }
            TransactionSynchronizationManager.bindResource(this, Boolean.TRUE);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    TransactionSynchronizationManager.unbindResource(TransactionalStore.this);
                    if (status == STATUS_ROLLED_BACK) {
                        restore.run();
                    }
                }
            });
        }
    }

    private static final class TransactionalCanvasRepository extends TransactionalStore implements CanvasRepository {

        private final Map<Id, Canvas> canvases = new HashMap<>();

        @Override
        public Optional<Canvas> findById(Id canvasId) {
            return Optional.ofNullable(canvases.get(canvasId));
        }

        @Override
        public List<Canvas> findAll(int limit, int offset) {
            return List.copyOf(canvases.values());
        }

        @Override
        public long count() {
            return canvases.size();
        }

        @Override
        public void save(Canvas canvas, long expectedVersion) {
            Map<Id, Canvas> snapshot = Map.copyOf(canvases);
            onRollback(() -> {
                canvases.clear();
                canvases.putAll(snapshot);
            });
            Canvas current = canvases.get(canvas.id());
            long currentVersion = current == null ? 0 : current.version();
            if (currentVersion != expectedVersion) {
                throw new BizException(CommunalErrorCode.CONFLICT, canvas.id().value());
            }
            canvases.put(canvas.id(), canvas);
        }

        @Override
        public void delete(Id canvasId) {
            canvases.remove(canvasId);
        }
    }

    private static final class TransactionalDocumentRepository extends TransactionalStore
            implements CanvasDocumentRepository {

        private final Map<Id, CanvasDocument> documents = new HashMap<>();

        @Override
        public Optional<CanvasDocument> findByCanvasId(Id canvasId) {
            return Optional.ofNullable(documents.get(canvasId));
        }

        @Override
        public void save(Id canvasId, CanvasDocument document, long expectedVersion) {
            Map<Id, CanvasDocument> snapshot = Map.copyOf(documents);
            onRollback(() -> {
                documents.clear();
                documents.putAll(snapshot);
            });
            documents.put(canvasId, document);
        }
    }

    private static final class TransactionalOperationLogRepository extends TransactionalStore
            implements OperationLogRepository {

        private final Map<MutationId, OperationReceipt> receipts = new HashMap<>();
        private int marks;
        private int failOnMark = -1;

        void failOnMark(int call) {
            failOnMark = call;
        }

        @Override
        public Optional<OperationReceipt> findReceipt(Id canvasId, MutationId idempotencyKey) {
            return Optional.ofNullable(receipts.get(idempotencyKey));
        }

        @Override
        public void markApplied(OperationReceipt receipt) {
            marks++;
            if (marks == failOnMark) {
                throw new BizException(CommunalErrorCode.INTERNAL_ERROR, receipt.idempotencyKey().value());
            }
            Map<MutationId, OperationReceipt> snapshot = Map.copyOf(receipts);
            onRollback(() -> {
                receipts.clear();
                receipts.putAll(snapshot);
            });
            receipts.put(receipt.idempotencyKey(), receipt);
        }
    }

    private static final class TransactionalSnapshotRepository extends TransactionalStore
            implements CanvasSnapshotRepository {

        private final List<CanvasSnapshot> saved = new ArrayList<>();

        @Override
        public void save(Canvas canvas, CanvasDocument document, Instant takenAt) {
            List<CanvasSnapshot> snapshot = List.copyOf(saved);
            onRollback(() -> {
                saved.clear();
                saved.addAll(snapshot);
            });
            saved.add(new CanvasSnapshot(canvas, document));
        }

        @Override
        public List<Canvas> recent(Id canvasId, int limit) {
            return List.of();
        }

        @Override
        public Optional<Instant> latestTakenAt(Id canvasId) {
            return Optional.empty();
        }

        @Override
        public Optional<CanvasSnapshot> findByVersion(Id canvasId, long version) {
            return Optional.empty();
        }

        @Override
        public List<CanvasSnapshotMeta> list(Id canvasId, int limit) {
            return List.of();
        }

        @Override
        public void prune(Id canvasId, int keep) {
        }
    }

    private static final class NoLeaseRepository implements CanvasEditLeaseRepository {

        @Override
        public Optional<LeaseRecord> find(Id canvasId, Id nodeId) {
            return Optional.empty();
        }

        @Override
        public Optional<LeaseRecord> findByToken(String token) {
            return Optional.empty();
        }

        @Override
        public List<LeaseRecord> findByCanvas(Id canvasId) {
            return List.of();
        }

        @Override
        public void save(LeaseRecord lease) {
            throw new AssertionError("save must not be called");
        }

        @Override
        public void delete(Id canvasId, Id nodeId) {
            throw new AssertionError("delete must not be called");
        }

        @Override
        public boolean tryGrant(LeaseRecord lease, Instant now) {
            throw new AssertionError("tryGrant must not be called");
        }

        @Override
        public boolean tryRenew(LeaseRecord lease, Instant now) {
            throw new AssertionError("tryRenew must not be called");
        }

        @Override
        public boolean tryRelease(Id canvasId, Id nodeId, String holder, String token) {
            throw new AssertionError("tryRelease must not be called");
        }
    }
}
