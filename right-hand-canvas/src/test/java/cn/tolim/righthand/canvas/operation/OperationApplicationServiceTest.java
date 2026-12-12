package cn.tolim.righthand.canvas.operation;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.web.MutationId;
import cn.tolim.righthand.domain.canvas.ApplyResult;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasDocumentRepository;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasEditLeaseRepository;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.CanvasSnapshot;
import cn.tolim.righthand.domain.canvas.CanvasSnapshotMeta;
import cn.tolim.righthand.domain.canvas.CanvasSnapshotRepository;
import cn.tolim.righthand.domain.canvas.FieldPrecondition;
import cn.tolim.righthand.domain.canvas.LeaseRecord;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.canvas.OperationLogRepository;
import cn.tolim.righthand.domain.canvas.OperationPreconditions;
import cn.tolim.righthand.domain.canvas.OperationReceipt;
import cn.tolim.righthand.domain.canvas.OperationTarget;
import cn.tolim.righthand.domain.canvas.SystemActor;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import cn.tolim.righthand.canvas.snapshot.SnapshotHasher;
import cn.tolim.righthand.canvas.error.CanvasErrorCode;

class OperationApplicationServiceTest {

    private static final long VERSION = 3;

    private final Id canvasId = Id.generate();
    private final Id textNodeId = Id.generate();
    private final Id imageNodeId = Id.generate();
    private final Id edgeId = Id.generate();
    private final RecordingTransactionManager transactionManager = new RecordingTransactionManager();
    private final FakeCanvasRepository canvasRepository = new FakeCanvasRepository();
    private final FakeCanvasDocumentRepository documentRepository = new FakeCanvasDocumentRepository();
    private final FakeOperationLogRepository operationLogRepository = new FakeOperationLogRepository();
    private final FakeSnapshotRepository snapshotRepository = new FakeSnapshotRepository();
    private final FakeLeaseRepository leaseRepository = new FakeLeaseRepository();
    private final OperationApplicationService service = service();

    private OperationApplicationService service() {
        OperationApplicationService created = new OperationApplicationService(
                canvasRepository, documentRepository, operationLogRepository, snapshotRepository, leaseRepository);
        created.useTransactions(transactionManager);
        return created;
    }

    @Test
    void addAppendsNodeFromParams() {
        Canvas current = canvas(VERSION);
        canvasRepository.canvases.put(canvasId, current);
        Id newNodeId = Id.generate();
        Map<String, Object> node = Map.of(
                "id", newNodeId.value(),
                "type", "image",
                "x", 5,
                "y", 6,
                "width", 80,
                "height", 90,
                "data", Map.of("src", "b.png"));

        service.apply(List.of(operation("element.add", null, Map.of("node", node), key("idem-add-0001"))));

        SavedCanvas saved = canvasRepository.saved.getFirst();
        assertEquals(VERSION, saved.expectedVersion());
        assertEquals(VERSION + 1, saved.canvas().version());
        assertEquals(3, saved.canvas().nodes().size());
        CanvasNode added = saved.canvas().nodes().get(2);
        assertEquals(newNodeId, added.id());
        assertEquals("image", added.type());
        assertEquals(5.0, added.x());
        assertEquals(6.0, added.y());
        assertEquals(80.0, added.width());
        assertEquals(90.0, added.height());
        assertEquals("b.png", added.data().get("src"));
        assertEquals(List.of(key("idem-add-0001")), operationLogRepository.marked);
        assertEquals(List.of(current), snapshotRepository.savedCanvases());
    }

    @Test
    void updateMergesProvidedFields() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        service.apply(List.of(operation("element.update", textNodeId,
                Map.of("x", 50, "width", 200, "data", Map.of("caption", "new")), key("idem-upd-0001"))));

        CanvasNode updated = canvasRepository.saved.getFirst().canvas().nodes().getFirst();
        assertEquals(50.0, updated.x());
        assertEquals(20.0, updated.y());
        assertEquals(200.0, updated.width());
        assertEquals(40.0, updated.height());
        assertEquals("text", updated.type());
        assertEquals("hello", updated.data().get("content"));
        assertEquals("new", updated.data().get("caption"));
    }

    @Test
    void moveSetsPosition() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        service.apply(List.of(operation("element.move", imageNodeId, Map.of("x", 7, "y", 8), key("idem-mov-0001"))));

        CanvasNode moved = canvasRepository.saved.getFirst().canvas().nodes().get(1);
        assertEquals(7.0, moved.x());
        assertEquals(8.0, moved.y());
        assertEquals(80.0, moved.width());
        assertEquals(90.0, moved.height());
    }

    @Test
    void removeDropsNodeAndIncidentEdges() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        service.apply(List.of(operation("element.remove", imageNodeId, Map.of(), key("idem-rem-0001"))));

        Canvas saved = canvasRepository.saved.getFirst().canvas();
        assertEquals(List.of(textNodeId), saved.nodes().stream().map(CanvasNode::id).toList());
        assertTrue(saved.edges().isEmpty());
    }

    @Test
    void rejectsBatchWhenCanvasVersionDiffers() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION + 1));

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("element.move", imageNodeId, Map.of("x", 7, "y", 8), key("idem-mov-0002")))),
                "expected version conflict");

        assertEquals(CanvasErrorCode.VERSION_CONFLICT, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
        assertTrue(operationLogRepository.marked.isEmpty());
        assertTrue(snapshotRepository.saved.isEmpty());
    }

    @Test
    void rejectsUnknownCanvas() {
        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("element.move", imageNodeId, Map.of("x", 7, "y", 8), key("idem-mov-0003")))));

        assertEquals(CanvasErrorCode.CANVAS_NOT_FOUND, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
    }

    @Test
    void rejectsBatchWhenAnotherEditorHoldsTheTargetNode() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        leaseRepository.store(activeLease(textNodeId, "editor-b"));

        BizException exception = assertThrows(BizException.class, () -> service.apply(
                List.of(operation("element.move", textNodeId, Map.of("x", 1, "y", 2), key("idem-lse-0001"))),
                "editor-a"));

        assertEquals(CanvasErrorCode.LEASE_HELD_BY_OTHER, exception.errorCode());
        assertEquals(List.of(textNodeId.value(), "editor-b"), exception.arguments());
        assertTrue(canvasRepository.saved.isEmpty());
        assertTrue(operationLogRepository.marked.isEmpty());
    }

    @Test
    void appliesBatchWhenTheEditorHoldsTheTargetLease() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        leaseRepository.store(activeLease(textNodeId, "editor-a"));

        service.apply(List.of(operation("element.move", textNodeId, Map.of("x", 1, "y", 2),
                key("idem-lse-0002"))), "editor-a");

        assertEquals(1.0, canvasRepository.saved.getFirst().canvas().nodes().getFirst().x());
    }

    @Test
    void appliesBatchWithoutAnEditorEvenWhenALeaseExists() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        leaseRepository.store(activeLease(textNodeId, "editor-b"));

        service.apply(List.of(operation("element.move", textNodeId, Map.of("x", 1, "y", 2), key("idem-lse-0003"))));

        assertEquals(1.0, canvasRepository.saved.getFirst().canvas().nodes().getFirst().x());
    }

    @Test
    void appliesBackgroundBatchThroughTheExplicitSystemActor() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        leaseRepository.store(activeLease(textNodeId, "editor-b"));

        service.apply(List.of(operation("element.move", textNodeId, Map.of("x", 1, "y", 2), key("idem-lse-0007"))),
                SystemActor.TASK_WORKER);

        assertEquals(1.0, canvasRepository.saved.getFirst().canvas().nodes().getFirst().x());
        assertEquals(1, transactionManager.committed());
    }

    @Test
    void ignoresExpiredLeases() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        leaseRepository.store(new LeaseRecord(canvasId, imageNodeId, "editor-b", "expired-token",
                Instant.now().minusSeconds(1)));

        service.apply(List.of(operation("element.move", imageNodeId, Map.of("x", 1, "y", 2),
                key("idem-lse-0004"))), "editor-a");

        assertEquals(1.0, canvasRepository.saved.getFirst().canvas().nodes().get(1).x());
    }

    @Test
    void rejectsTheBatchWhenOnlyOneTargetCarriesAForeignLease() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        leaseRepository.store(activeLease(imageNodeId, "editor-b"));

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("element.move", textNodeId, Map.of("x", 7, "y", 8), key("idem-lse-0005")),
                operation("element.move", imageNodeId, Map.of("x", 9, "y", 9), key("idem-lse-0006"))), "editor-a"));

        assertEquals(CanvasErrorCode.LEASE_HELD_BY_OTHER, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
    }

    private LeaseRecord activeLease(Id nodeId, String holder) {
        return new LeaseRecord(canvasId, nodeId, holder, "lease-token", Instant.now().plusSeconds(60));
    }

    @Test
    void rejectsBatchWhenFieldPreconditionFails() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        OperationPreconditions preconditions = new OperationPreconditions(null,
                List.of(new FieldPrecondition("x", 99)));

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("element.move", textNodeId, Map.of("x", 1, "y", 2), preconditions,
                        key("idem-pre-0001"), VERSION))));

        assertEquals(CanvasErrorCode.PRECONDITION_FAILED, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
        assertTrue(operationLogRepository.marked.isEmpty());
    }

    @Test
    void acceptsBatchWhenFieldPreconditionsMatch() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        OperationPreconditions preconditions = new OperationPreconditions(null, List.of(
                new FieldPrecondition("id", textNodeId.value()),
                new FieldPrecondition("type", "text"),
                new FieldPrecondition("width", 120),
                new FieldPrecondition("data.content", "hello")));

        service.apply(List.of(operation("element.move", textNodeId, Map.of("x", 1, "y", 2), preconditions,
                key("idem-pre-0002"), VERSION)));

        assertEquals(1, canvasRepository.saved.size());
        assertEquals(1.0, canvasRepository.saved.getFirst().canvas().nodes().getFirst().x());
    }

    @Test
    void rejectsBatchWhenSnapshotHashMismatches() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        OperationPreconditions preconditions = new OperationPreconditions("deadbeef", null);

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("element.move", textNodeId, Map.of("x", 1, "y", 2), preconditions,
                        key("idem-pre-0003"), VERSION))));

        assertEquals(CanvasErrorCode.PRECONDITION_FAILED, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
    }

    @Test
    void acceptsBatchWhenSnapshotHashMatches() {
        Canvas current = canvas(VERSION);
        canvasRepository.canvases.put(canvasId, current);
        OperationPreconditions preconditions =
                new OperationPreconditions(new SnapshotHasher().hash(current), null);

        service.apply(List.of(operation("element.move", textNodeId, Map.of("x", 1, "y", 2), preconditions,
                key("idem-pre-0004"), VERSION)));

        assertEquals(1, canvasRepository.saved.size());
    }

    @Test
    void replaysWithoutApplyingWhenEveryKeyIsApplied() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        MutationId firstKey = key("idem-rep-0001");
        MutationId secondKey = key("idem-rep-0002");
        Operation first = operation("element.move", textNodeId, Map.of("x", 1, "y", 1), firstKey);
        Operation second = operation("element.remove", imageNodeId, Map.of(), secondKey);
        operationLogRepository.applied(firstKey, first);
        operationLogRepository.applied(secondKey, second);

        ApplyResult result = service.apply(List.of(first, second));

        assertTrue(result.replayed());
        assertEquals(List.of(firstKey, secondKey),
                result.receipts().stream().map(OperationReceipt::idempotencyKey).toList());
        assertTrue(canvasRepository.saved.isEmpty());
        assertEquals(0, canvasRepository.findCalls);
        assertTrue(operationLogRepository.marked.isEmpty());
        assertTrue(snapshotRepository.saved.isEmpty());
        assertTrue(documentRepository.saved.isEmpty());
    }

    @Test
    void rejectsReplayWhenTheIdempotencyKeyCarriesADifferentPayload() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        MutationId appliedKey = key("idem-rep-0005");
        operationLogRepository.applied(appliedKey,
                operation("element.move", textNodeId, Map.of("x", 1, "y", 1), appliedKey));

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("element.move", textNodeId, Map.of("x", 2, "y", 1), appliedKey))));

        assertEquals(CanvasErrorCode.PRECONDITION_FAILED, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
        assertTrue(operationLogRepository.marked.isEmpty());
    }

    @Test
    void appliedBatchReportsReceiptsWithoutReplay() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        MutationId key = key("idem-rcp-0001");

        ApplyResult result = service.apply(List.of(
                operation("element.move", textNodeId, Map.of("x", 1, "y", 1), key)));

        assertFalse(result.replayed());
        assertEquals(1, result.receipts().size());
        OperationReceipt receipt = result.receipts().getFirst();
        assertEquals(key, receipt.idempotencyKey());
        assertEquals(64, receipt.digest().length());
        assertEquals(Map.of("canvasVersion", VERSION + 1), receipt.result());
        assertEquals(VERSION, receipt.baseRevision());
        assertNotNull(receipt.appliedAt());
        assertEquals(List.of(key), operationLogRepository.marked);
    }

    @Test
    void operationDigestIsStableForEquivalentOperations() {
        Operation operation = operation("element.move", textNodeId, Map.of("x", 1, "y", 2), key("idem-dgt-0001"));
        Operation same = new Operation(operation.operationId(), operation.taskId(), operation.type(),
                operation.target(), Map.of("y", 2, "x", 1), null, operation.idempotencyKey(), VERSION);
        Operation different = operation("element.move", textNodeId, Map.of("x", 9, "y", 2), key("idem-dgt-0001"));

        OperationDigest digest = new OperationDigest();

        assertEquals(digest.digest(operation), digest.digest(same));
        assertTrue(!digest.digest(operation).equals(digest.digest(different)));
    }

    @Test
    void rejectsBatchWhenOnlySomeKeysAreApplied() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        operationLogRepository.applied(key("idem-rep-0003"));

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("element.move", textNodeId, Map.of("x", 1, "y", 1), key("idem-rep-0003")),
                operation("element.remove", imageNodeId, Map.of(), key("idem-rep-0004")))));

        assertEquals(CanvasErrorCode.INVALID_OPERATION_BATCH, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
        assertTrue(operationLogRepository.marked.isEmpty());
    }

    @Test
    void rejectsUnknownOperationType() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("layer.add", null, Map.of(), key("idem-unk-0001")))));

        assertEquals(CanvasErrorCode.UNKNOWN_OPERATION_TYPE, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
        assertTrue(operationLogRepository.marked.isEmpty());
    }

    @Test
    void rejectsEmptyBatch() {
        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of()));

        assertEquals(CanvasErrorCode.INVALID_OPERATION_BATCH, exception.errorCode());
    }

    @Test
    void rejectsBatchWithMixedCanvasIds() {
        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("element.move", textNodeId, Map.of("x", 1, "y", 1), key("idem-mix-0001")),
                operation("element.move", Id.generate(), textNodeId, Map.of("x", 1, "y", 1), null,
                        key("idem-mix-0002"), VERSION))));

        assertEquals(CanvasErrorCode.INVALID_OPERATION_BATCH, exception.errorCode());
    }

    @Test
    void rejectsBatchWithMixedCanvasVersions() {
        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("element.move", textNodeId, Map.of("x", 1, "y", 1), key("idem-mix-0003")),
                operation("element.move", canvasId, textNodeId, Map.of("x", 1, "y", 1), null,
                        key("idem-mix-0004"), VERSION + 1))));

        assertEquals(CanvasErrorCode.INVALID_OPERATION_BATCH, exception.errorCode());
    }

    @Test
    void rejectsUpdateWithoutElementId() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("element.update", null, Map.of("x", 1), key("idem-upd-0002")))));

        assertEquals(CanvasErrorCode.INVALID_OPERATION_BATCH, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
    }

    @Test
    void rejectsFieldPreconditionWithoutElementId() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        OperationPreconditions preconditions = new OperationPreconditions(null,
                List.of(new FieldPrecondition("x", 10)));
        Map<String, Object> node = Map.of(
                "id", Id.generate().value(),
                "type", "text",
                "x", 1,
                "y", 1,
                "width", 10,
                "height", 10);

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("element.add", null, Map.of("node", node), preconditions,
                        key("idem-pre-0005"), VERSION))));

        assertEquals(CanvasErrorCode.INVALID_OPERATION_BATCH, exception.errorCode());
    }

    @Test
    void appliesNothingWhenAnyOperationFails() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("element.move", textNodeId, Map.of("x", 1, "y", 1), key("idem-ato-0001")),
                operation("element.remove", Id.generate(), Map.of(), key("idem-ato-0002")))));

        assertEquals(CanvasErrorCode.INVALID_OPERATION_BATCH, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
        assertTrue(operationLogRepository.marked.isEmpty());
    }

    @Test
    void skipsSnapshotWhenRecentSnapshotExists() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        snapshotRepository.latest.put(canvasId, Instant.now().minus(Duration.ofSeconds(30)));

        service.apply(List.of(operation("element.move", imageNodeId, Map.of("x", 7, "y", 8), key("idem-snp-0001"))));

        assertTrue(snapshotRepository.saved.isEmpty());
        assertEquals(1, canvasRepository.saved.size());
    }

    @Test
    void capturesSnapshotAfterTheDefaultOneMinuteInterval() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        snapshotRepository.latest.put(canvasId, Instant.now().minus(Duration.ofMinutes(2)));

        service.apply(List.of(operation("element.move", imageNodeId, Map.of("x", 7, "y", 8), key("idem-snp-0011"))));

        assertEquals(1, snapshotRepository.saved.size());
    }

    @Test
    void capturesSnapshotWhenLatestIsStale() {
        Canvas current = canvas(VERSION);
        canvasRepository.canvases.put(canvasId, current);
        snapshotRepository.latest.put(canvasId, Instant.now().minus(Duration.ofMinutes(6)));

        service.apply(List.of(operation("element.move", imageNodeId, Map.of("x", 7, "y", 8), key("idem-snp-0002"))));

        assertEquals(List.of(current), snapshotRepository.savedCanvases());
        assertEquals(1, snapshotRepository.savedAt.size());
        assertEquals(VERSION, snapshotRepository.saved.getFirst().canvas().version());
        assertEquals(1, canvasRepository.saved.size());
    }

    @Test
    void capturesSnapshotWithTheCurrentDocument() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        CanvasDocument document = new CanvasDocument("Board", Map.of("x", 10, "y", 20, "zoom", 2));
        documentRepository.documents.put(canvasId, document);
        snapshotRepository.latest.put(canvasId, Instant.now().minus(Duration.ofMinutes(6)));

        service.apply(List.of(operation("element.move", imageNodeId, Map.of("x", 7, "y", 8), key("idem-snp-0009"))));

        assertEquals(document, snapshotRepository.saved.getFirst().document());
    }

    @Test
    void capturesSnapshotWithTheDefaultDocumentWhenNoneIsStored() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        snapshotRepository.latest.put(canvasId, Instant.now().minus(Duration.ofMinutes(6)));

        service.apply(List.of(operation("element.move", imageNodeId, Map.of("x", 7, "y", 8), key("idem-snp-0010"))));

        assertEquals(CanvasDocument.empty(), snapshotRepository.saved.getFirst().document());
    }

    @Test
    void skipsSnapshotWhenLatestSnapshotHoldsCurrentVersion() {
        Canvas current = canvas(VERSION);
        canvasRepository.canvases.put(canvasId, current);
        snapshotRepository.save(current, CanvasDocument.empty(), Instant.now().minus(Duration.ofMinutes(10)));

        service.apply(List.of(operation("element.move", imageNodeId, Map.of("x", 7, "y", 8), key("idem-snp-0003"))));

        assertEquals(1, snapshotRepository.saved.size());
        assertEquals(1, canvasRepository.saved.size());
    }

    @Test
    void capturesSnapshotWhenLatestSnapshotHoldsOlderVersion() {
        Canvas current = canvas(VERSION);
        canvasRepository.canvases.put(canvasId, current);
        Canvas older = new Canvas(canvasId, VERSION - 1, current.nodes(), current.edges());
        snapshotRepository.save(older, CanvasDocument.empty(), Instant.now().minus(Duration.ofMinutes(10)));

        service.apply(List.of(operation("element.move", imageNodeId, Map.of("x", 7, "y", 8), key("idem-snp-0004"))));

        assertEquals(List.of(older, current), snapshotRepository.savedCanvases());
    }

    @Test
    void capturesSnapshotInsideDefaultIntervalWhenConfiguredShorter() {
        OperationApplicationService frequent = new OperationApplicationService(
                canvasRepository, documentRepository, operationLogRepository, snapshotRepository, leaseRepository,
                Duration.ofMinutes(1));
        frequent.useTransactions(transactionManager);
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        snapshotRepository.latest.put(canvasId, Instant.now().minus(Duration.ofMinutes(2)));

        frequent.apply(List.of(operation("element.move", imageNodeId, Map.of("x", 7, "y", 8), key("idem-snp-0005"))));

        assertEquals(1, snapshotRepository.saved.size());
    }

    @Test
    void prunesToTheConfiguredHistoryLimit() {
        OperationApplicationService bounded = new OperationApplicationService(
                canvasRepository, documentRepository, operationLogRepository, snapshotRepository, leaseRepository,
                Duration.ofMinutes(1), 5);
        bounded.useTransactions(transactionManager);
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        bounded.apply(List.of(operation("element.move", imageNodeId, Map.of("x", 7, "y", 8), key("idem-snp-0012"))));

        assertEquals(List.of(5), snapshotRepository.pruned);
    }

    @Test
    void updateAppliesLeafPathPatchInsideData() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        service.apply(List.of(operation("element.update", textNodeId,
                Map.of("patch", Map.of("x", 42, "data.caption", "new"),
                        "before", Map.of("x", 10, "data.content", "hello")),
                key("idem-ptc-0001"))));

        CanvasNode patched = canvasRepository.saved.getFirst().canvas().nodes().getFirst();
        assertEquals(42.0, patched.x());
        assertEquals(20.0, patched.y());
        assertEquals("hello", patched.data().get("content"));
        assertEquals("new", patched.data().get("caption"));
    }

    @Test
    void updateRemovesDataLeafWhenPatchValueIsNull() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        Map<String, Object> patch = new HashMap<>();
        patch.put("data.content", null);

        service.apply(List.of(operation("element.update", textNodeId,
                Map.of("patch", patch, "before", Map.of("data.content", "hello")),
                key("idem-ptc-0002"))));

        CanvasNode patched = canvasRepository.saved.getFirst().canvas().nodes().getFirst();
        assertTrue(patched.data().isEmpty());
    }

    @Test
    void updateCreatesNestedDataMapForLeafPatch() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        Map<String, Object> before = new HashMap<>();
        before.put("data.style", null);

        service.apply(List.of(operation("element.update", textNodeId,
                Map.of("patch", Map.of("data.style.fill", "#fff"), "before", before),
                key("idem-ptc-0003"))));

        CanvasNode patched = canvasRepository.saved.getFirst().canvas().nodes().getFirst();
        assertEquals(Map.of("fill", "#fff"), patched.data().get("style"));
    }

    @Test
    void updateRejectsPatchWhenBeforeValueDiffers() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("element.update", textNodeId,
                        Map.of("patch", Map.of("x", 42), "before", Map.of("x", 99)),
                        key("idem-ptc-0004")))));

        assertEquals(CanvasErrorCode.PRECONDITION_FAILED, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
        assertTrue(operationLogRepository.marked.isEmpty());
    }

    @Test
    void updateConvergesWhenPatchValueIsAlreadyApplied() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        service.apply(List.of(operation("element.update", textNodeId,
                Map.of("patch", Map.of("x", 10), "before", Map.of("x", 99)),
                key("idem-ptc-0005"))));

        CanvasNode patched = canvasRepository.saved.getFirst().canvas().nodes().getFirst();
        assertEquals(10.0, patched.x());
    }

    @Test
    void updateRejectsPatchWithoutBaseline() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("element.update", textNodeId, Map.of("patch", Map.of("x", 42)),
                        key("idem-ptc-0006")))));

        assertEquals(CanvasErrorCode.INVALID_OPERATION_BATCH, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
    }

    @Test
    void updateRejectsPatchOfNodeId() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("element.update", textNodeId,
                        Map.of("patch", Map.of("id", Id.generate().value()),
                                "before", Map.of("type", "text")),
                        key("idem-ptc-0007")))));

        assertEquals(CanvasErrorCode.INVALID_OPERATION_BATCH, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
    }

    @Test
    void updateRejectsPatchMixedWithLegacyFields() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        Map<String, Object> params = new HashMap<>();
        params.put("patch", Map.of("x", 42));
        params.put("before", Map.of("x", 10));
        params.put("y", 3);

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("element.update", textNodeId, params, key("idem-ptc-0008")))));

        assertEquals(CanvasErrorCode.INVALID_OPERATION_BATCH, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
    }

    @Test
    void addIsIdempotentForAlreadyPresentIdenticalNode() {
        Canvas current = canvas(VERSION);
        canvasRepository.canvases.put(canvasId, current);
        Map<String, Object> node = Map.of(
                "id", textNodeId.value(), "type", "text", "x", 10, "y", 20,
                "width", 120, "height", 40, "data", Map.of("content", "hello"));

        service.apply(List.of(operation("element.add", null, Map.of("node", node), key("idem-add-0002"))));

        Canvas saved = canvasRepository.saved.getFirst().canvas();
        assertEquals(2, saved.nodes().size());
        assertTrue(snapshotRepository.saved.isEmpty());
    }

    @Test
    void addRejectsAlreadyPresentNodeWithDifferentContent() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        Map<String, Object> node = Map.of(
                "id", textNodeId.value(), "type", "text", "x", 10, "y", 20,
                "width", 120, "height", 40, "data", Map.of("content", "other"));

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("element.add", null, Map.of("node", node), key("idem-add-0003")))));

        assertEquals(CanvasErrorCode.PRECONDITION_FAILED, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
        assertTrue(operationLogRepository.marked.isEmpty());
    }

    @Test
    void removeRejectsMismatchedExpectedBaseline() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("element.remove", imageNodeId, Map.of("expected", Map.of("type", "text")),
                        key("idem-rem-0002")))));

        assertEquals(CanvasErrorCode.PRECONDITION_FAILED, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
        assertTrue(operationLogRepository.marked.isEmpty());
    }

    @Test
    void removeAcceptsMatchingExpectedBaseline() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        service.apply(List.of(operation("element.remove", imageNodeId,
                Map.of("expected", Map.of("type", "image", "data", Map.of("src", "a.png"))),
                key("idem-rem-0003"))));

        Canvas saved = canvasRepository.saved.getFirst().canvas();
        assertEquals(List.of(textNodeId), saved.nodes().stream().map(CanvasNode::id).toList());
        assertTrue(saved.edges().isEmpty());
    }

    @Test
    void acceptsBatchWhenNestedDataPreconditionMatches() {
        CanvasNode nested = new CanvasNode(textNodeId, "text", 10, 20, 120, 40,
                Map.of("meta", Map.of("lang", "zh")));
        canvasRepository.canvases.put(canvasId, new Canvas(canvasId, VERSION, List.of(nested), List.of()));
        OperationPreconditions preconditions = new OperationPreconditions(null,
                List.of(new FieldPrecondition("data.meta.lang", "zh")));

        service.apply(List.of(operation("element.move", textNodeId, Map.of("x", 1, "y", 2), preconditions,
                key("idem-pre-0006"), VERSION)));

        assertEquals(1, canvasRepository.saved.size());
    }

    @Test
    void rejectsBatchWhenNestedDataPreconditionMismatches() {
        CanvasNode nested = new CanvasNode(textNodeId, "text", 10, 20, 120, 40,
                Map.of("meta", Map.of("lang", "zh")));
        canvasRepository.canvases.put(canvasId, new Canvas(canvasId, VERSION, List.of(nested), List.of()));
        OperationPreconditions preconditions = new OperationPreconditions(null,
                List.of(new FieldPrecondition("data.meta.lang", "en")));

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("element.move", textNodeId, Map.of("x", 1, "y", 2), preconditions,
                        key("idem-pre-0007"), VERSION))));

        assertEquals(CanvasErrorCode.PRECONDITION_FAILED, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
    }

    @Test
    void treatsNullFieldPreconditionAsAbsentField() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        OperationPreconditions preconditions = new OperationPreconditions(null,
                List.of(new FieldPrecondition("data.missing", null)));

        service.apply(List.of(operation("element.move", textNodeId, Map.of("x", 1, "y", 2), preconditions,
                key("idem-pre-0008"), VERSION)));

        assertEquals(1, canvasRepository.saved.size());
    }

    @Test
    void addConnectionAppendsEdgeWhenEndpointsExist() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        Id newEdgeId = Id.generate();
        Map<String, Object> edge = Map.of(
                "id", newEdgeId.value(),
                "sourceNodeId", imageNodeId.value(),
                "targetNodeId", textNodeId.value(),
                "type", "arrow",
                "data", Map.of("label", "back"));

        service.apply(List.of(operation("connection.add", null, Map.of("edge", edge), key("idem-con-0001"))));

        Canvas saved = canvasRepository.saved.getFirst().canvas();
        assertEquals(2, saved.edges().size());
        CanvasEdge added = saved.edges().get(1);
        assertEquals(newEdgeId, added.id());
        assertEquals(imageNodeId, added.sourceNodeId());
        assertEquals(textNodeId, added.targetNodeId());
        assertEquals("arrow", added.type());
        assertEquals("back", added.data().get("label"));
        assertEquals(List.of(key("idem-con-0001")), operationLogRepository.marked);
    }

    @Test
    void addConnectionRejectsMissingEndpointNode() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        Map<String, Object> edge = Map.of(
                "id", Id.generate().value(),
                "sourceNodeId", textNodeId.value(),
                "targetNodeId", Id.generate().value(),
                "type", "arrow");

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("connection.add", null, Map.of("edge", edge), key("idem-con-0002")))));

        assertEquals(CanvasErrorCode.INVALID_OPERATION_BATCH, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
        assertTrue(operationLogRepository.marked.isEmpty());
    }

    @Test
    void addConnectionIsIdempotentForIdenticalEdge() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        Map<String, Object> edge = Map.of(
                "id", edgeId.value(),
                "sourceNodeId", textNodeId.value(),
                "targetNodeId", imageNodeId.value(),
                "type", "connects",
                "data", Map.of());

        service.apply(List.of(operation("connection.add", null, Map.of("edge", edge), key("idem-con-0003"))));

        Canvas saved = canvasRepository.saved.getFirst().canvas();
        assertEquals(1, saved.edges().size());
        assertEquals(edgeId, saved.edges().getFirst().id());
    }

    @Test
    void addConnectionRejectsExistingEdgeWithDifferentContent() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        Map<String, Object> edge = Map.of(
                "id", edgeId.value(),
                "sourceNodeId", textNodeId.value(),
                "targetNodeId", imageNodeId.value(),
                "type", "line");

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("connection.add", null, Map.of("edge", edge), key("idem-con-0004")))));

        assertEquals(CanvasErrorCode.PRECONDITION_FAILED, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
    }

    @Test
    void updateConnectionPatchesTypeAndData() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        service.apply(List.of(operation("connection.update", edgeId,
                Map.of("patch", Map.of("type", "line", "data.label", "updated"),
                        "before", Map.of("type", "connects")),
                key("idem-con-0005"))));

        CanvasEdge patched = canvasRepository.saved.getFirst().canvas().edges().getFirst();
        assertEquals("line", patched.type());
        assertEquals("updated", patched.data().get("label"));
        assertEquals(textNodeId, patched.sourceNodeId());
        assertEquals(imageNodeId, patched.targetNodeId());
    }

    @Test
    void updateConnectionRejectsEndpointPatch() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("connection.update", edgeId,
                        Map.of("patch", Map.of("sourceNodeId", Id.generate().value()),
                                "before", Map.of("type", "connects")),
                        key("idem-con-0006")))));

        assertEquals(CanvasErrorCode.INVALID_OPERATION_BATCH, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
    }

    @Test
    void updateConnectionRejectsEndpointBaseline() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("connection.update", edgeId,
                        Map.of("patch", Map.of("type", "line"),
                                "before", Map.of("targetNodeId", imageNodeId.value())),
                        key("idem-con-0007")))));

        assertEquals(CanvasErrorCode.INVALID_OPERATION_BATCH, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
    }

    @Test
    void updateConnectionRejectsMissingEdge() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("connection.update", Id.generate(),
                        Map.of("patch", Map.of("type", "line"), "before", Map.of("type", "connects")),
                        key("idem-con-0008")))));

        assertEquals(CanvasErrorCode.PRECONDITION_FAILED, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
    }

    @Test
    void updateConnectionRejectsStaleBaseline() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("connection.update", edgeId,
                        Map.of("patch", Map.of("type", "line"), "before", Map.of("type", "dashed")),
                        key("idem-con-0009")))));

        assertEquals(CanvasErrorCode.PRECONDITION_FAILED, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
    }

    @Test
    void updateConnectionConvergesWhenPatchValueIsAlreadyApplied() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        service.apply(List.of(operation("connection.update", edgeId,
                Map.of("patch", Map.of("type", "connects"), "before", Map.of("type", "dashed")),
                key("idem-con-0010"))));

        CanvasEdge patched = canvasRepository.saved.getFirst().canvas().edges().getFirst();
        assertEquals("connects", patched.type());
    }

    @Test
    void removeConnectionDropsEdge() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        service.apply(List.of(operation("connection.remove", edgeId, Map.of(), key("idem-con-0011"))));

        Canvas saved = canvasRepository.saved.getFirst().canvas();
        assertTrue(saved.edges().isEmpty());
        assertEquals(2, saved.nodes().size());
    }

    @Test
    void removeConnectionRejectsMissingEdge() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("connection.remove", Id.generate(), Map.of(), key("idem-con-0012")))));

        assertEquals(CanvasErrorCode.PRECONDITION_FAILED, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
    }

    @Test
    void removeConnectionRejectsMismatchedBaseline() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("connection.remove", edgeId, Map.of("expected", Map.of("type", "arrow")),
                        key("idem-con-0013")))));

        assertEquals(CanvasErrorCode.PRECONDITION_FAILED, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
    }

    @Test
    void removeConnectionRejectsMissingEdgeId() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("connection.remove", null, Map.of(), key("idem-con-0014")))));

        assertEquals(CanvasErrorCode.INVALID_OPERATION_BATCH, exception.errorCode());
    }

    @Test
    void prunesHistoryToTheBoundedLimitAfterCapture() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        service.apply(List.of(operation("element.move", imageNodeId, Map.of("x", 7, "y", 8), key("idem-snp-0006"))));

        assertEquals(1, snapshotRepository.saved.size());
        assertEquals(List.of(OperationApplicationService.DEFAULT_SNAPSHOT_HISTORY_LIMIT), snapshotRepository.pruned);
        assertEquals(200, OperationApplicationService.DEFAULT_SNAPSHOT_HISTORY_LIMIT);
    }

    @Test
    void skipsPruneWhenNoSnapshotIsCaptured() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        snapshotRepository.latest.put(canvasId, Instant.now().minus(Duration.ofSeconds(30)));

        service.apply(List.of(operation("element.move", imageNodeId, Map.of("x", 7, "y", 8), key("idem-snp-0007"))));

        assertTrue(snapshotRepository.pruned.isEmpty());
    }

    @Test
    void canvasUpdatePatchesTitleAndViewport() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        documentRepository.documents.put(canvasId, new CanvasDocument("Draft", Map.of("x", 1, "y", 2, "zoom", 1)));

        service.apply(List.of(documentOperation(Map.of(
                "patch", Map.of("title", "Final", "viewport.zoom", 2),
                "before", Map.of("title", "Draft", "viewport.zoom", 1)), key("idem-doc-0001"))));

        SavedDocument saved = documentRepository.saved.getFirst();
        assertEquals(canvasId, saved.canvasId());
        assertEquals("Final", saved.document().title());
        assertEquals(Map.of("x", 1, "y", 2, "zoom", 2), saved.document().viewport());
        assertEquals(VERSION + 1, saved.expectedVersion());
        assertEquals(1, canvasRepository.saved.size());
    }

    @Test
    void canvasUpdateStartsFromDocumentDefaultsWhenNoneIsStored() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        service.apply(List.of(documentOperation(Map.of(
                "patch", Map.of("viewport.x", 40, "viewport.y", 50),
                "before", Map.of("viewport.x", 0, "viewport.y", 0)), key("idem-doc-0002"))));

        CanvasDocument saved = documentRepository.saved.getFirst().document();
        assertEquals(CanvasDocument.empty().viewport().get("zoom"), saved.viewport().get("zoom"));
        assertEquals(40, saved.viewport().get("x"));
        assertEquals(50, saved.viewport().get("y"));
    }

    @Test
    void canvasUpdateRejectsUnknownPathWithoutSavingAnything() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                documentOperation(Map.of("patch", Map.of("viewport.skew", 1),
                        "before", Map.of("title", "Draft")), key("idem-doc-0003")))));

        assertEquals(CanvasErrorCode.INVALID_OPERATION_BATCH, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
        assertTrue(documentRepository.saved.isEmpty());
    }

    @Test
    void canvasUpdateRejectsStaleBaseline() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        documentRepository.documents.put(canvasId, new CanvasDocument("Draft", Map.of("x", 0, "y", 0, "zoom", 1)));

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                documentOperation(Map.of("patch", Map.of("title", "Final"),
                        "before", Map.of("title", "Other")), key("idem-doc-0004")))));

        assertEquals(CanvasErrorCode.PRECONDITION_FAILED, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
        assertTrue(documentRepository.saved.isEmpty());
    }

    @Test
    void canvasUpdateRequiresPatchAndBaseline() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                documentOperation(Map.of("patch", Map.of("title", "Final")), key("idem-doc-0005")))));

        assertEquals(CanvasErrorCode.INVALID_OPERATION_BATCH, exception.errorCode());
        assertTrue(documentRepository.saved.isEmpty());
    }

    @Test
    void canvasUpdateBatchStaysAtomicWithElementOperations() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("element.move", imageNodeId, Map.of("x", 7, "y", 8), key("idem-doc-0006")),
                documentOperation(Map.of("patch", Map.of("unknown", "x"),
                        "before", Map.of("title", "Draft")), key("idem-doc-0007")))));

        assertEquals(CanvasErrorCode.INVALID_OPERATION_BATCH, exception.errorCode());
        assertTrue(canvasRepository.saved.isEmpty());
        assertTrue(documentRepository.saved.isEmpty());
        assertTrue(operationLogRepository.marked.isEmpty());
    }

    @Test
    void acceptsBatchWhenEdgeFieldPreconditionsMatch() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        OperationPreconditions preconditions = new OperationPreconditions(null, List.of(
                new FieldPrecondition("type", "connects"),
                new FieldPrecondition("sourceNodeId", textNodeId.value()),
                new FieldPrecondition("data.label", null)));

        service.apply(List.of(operation("connection.update", edgeId,
                Map.of("patch", Map.of("type", "line"), "before", Map.of("type", "connects")),
                preconditions, key("idem-con-0015"), VERSION)));

        assertEquals("line", canvasRepository.saved.getFirst().canvas().edges().getFirst().type());
    }

    @Test
    void rejectsBatchWhenEdgeFieldPreconditionsMismatch() {
        canvasRepository.canvases.put(canvasId, canvas(VERSION));
        OperationPreconditions preconditions = new OperationPreconditions(null,
                List.of(new FieldPrecondition("type", "dashed")));

        BizException exception = assertThrows(BizException.class, () -> service.apply(List.of(
                operation("connection.update", edgeId,
                        Map.of("patch", Map.of("type", "line"), "before", Map.of("type", "connects")),
                        preconditions, key("idem-con-0016"), VERSION))));

        assertEquals(CanvasErrorCode.PRECONDITION_FAILED, exception.errorCode());
        assertEquals(List.of("type"), exception.arguments());
        assertTrue(canvasRepository.saved.isEmpty());
    }

    private Canvas canvas(long version) {
        CanvasNode text = new CanvasNode(textNodeId, "text", 10, 20, 120, 40, Map.of("content", "hello"));
        CanvasNode image = new CanvasNode(imageNodeId, "image", 30, 40, 80, 90, Map.of("src", "a.png"));
        CanvasEdge edge = new CanvasEdge(edgeId, textNodeId, imageNodeId, "connects", Map.of());
        return new Canvas(canvasId, version, List.of(text, image), List.of(edge));
    }

    private Operation operation(String type, Id elementId, Map<String, Object> params, MutationId key) {
        return operation(type, canvasId, elementId, params, null, key, VERSION);
    }

    private Operation documentOperation(Map<String, Object> params, MutationId key) {
        return operation("canvas.update", canvasId, null, params, null, key, VERSION);
    }

    private Operation operation(String type, Id elementId, Map<String, Object> params,
                                OperationPreconditions preconditions, MutationId key, long version) {
        return operation(type, canvasId, elementId, params, preconditions, key, version);
    }

    private static Operation operation(String type, Id canvasId, Id elementId, Map<String, Object> params,
                                       OperationPreconditions preconditions, MutationId key, long version) {
        return new Operation(Id.generate(), Id.generate(), type, new OperationTarget(canvasId, elementId),
                params, preconditions, key, version);
    }

    private static MutationId key(String value) {
        return new MutationId(value);
    }

    private record SavedCanvas(Canvas canvas, long expectedVersion) {
    }

    private static final class FakeCanvasRepository implements CanvasRepository {

        private final Map<Id, Canvas> canvases = new HashMap<>();
        private final List<SavedCanvas> saved = new ArrayList<>();
        private int findCalls;

        @Override
        public Optional<Canvas> findById(Id canvasId) {
            findCalls++;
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
            saved.add(new SavedCanvas(canvas, expectedVersion));
            canvases.put(canvas.id(), canvas);
        }

        @Override
        public void delete(Id canvasId) {
            canvases.remove(canvasId);
        }
    }

    private static final class FakeCanvasDocumentRepository implements CanvasDocumentRepository {

        private final Map<Id, CanvasDocument> documents = new HashMap<>();
        private final List<SavedDocument> saved = new ArrayList<>();

        @Override
        public Optional<CanvasDocument> findByCanvasId(Id canvasId) {
            return Optional.ofNullable(documents.get(canvasId));
        }

        @Override
        public void save(Id canvasId, CanvasDocument document, long expectedVersion) {
            saved.add(new SavedDocument(canvasId, document, expectedVersion));
            documents.put(canvasId, document);
        }
    }

    private record SavedDocument(Id canvasId, CanvasDocument document, long expectedVersion) {
    }

    private static final class FakeOperationLogRepository implements OperationLogRepository {

        private final OperationDigest digest = new OperationDigest();
        private final Map<MutationId, String> applied = new HashMap<>();
        private final List<MutationId> marked = new ArrayList<>();

        void applied(MutationId key, Operation operation) {
            applied.put(key, digest.digest(operation));
        }

        void applied(MutationId key) {
            applied.put(key, "b".repeat(64));
        }

        @Override
        public Optional<OperationReceipt> findReceipt(Id canvasId, MutationId idempotencyKey) {
            String recorded = applied.get(idempotencyKey);
            if (recorded == null) {
                return Optional.empty();
            }
            return Optional.of(new OperationReceipt(canvasId, idempotencyKey, Id.generate(),
                    recorded, Map.of("canvasVersion", VERSION), VERSION, Instant.EPOCH));
        }

        @Override
        public void markApplied(OperationReceipt receipt) {
            applied.put(receipt.idempotencyKey(), receipt.digest());
            marked.add(receipt.idempotencyKey());
        }
    }

    private static final class FakeSnapshotRepository implements CanvasSnapshotRepository {

        private final Map<Id, Instant> latest = new HashMap<>();
        private final List<CanvasSnapshot> saved = new ArrayList<>();
        private final List<Instant> savedAt = new ArrayList<>();
        private final List<Integer> pruned = new ArrayList<>();

        @Override
        public void save(Canvas canvas, CanvasDocument document, Instant takenAt) {
            saved.add(new CanvasSnapshot(canvas, document));
            savedAt.add(takenAt);
            latest.put(canvas.id(), takenAt);
        }

        List<Canvas> savedCanvases() {
            return saved.stream().map(CanvasSnapshot::canvas).toList();
        }

        @Override
        public List<Canvas> recent(Id canvasId, int limit) {
            List<Canvas> ordered = new ArrayList<>(savedCanvases());
            Collections.reverse(ordered);
            return List.copyOf(ordered.subList(0, Math.min(limit, ordered.size())));
        }

        @Override
        public Optional<Instant> latestTakenAt(Id canvasId) {
            return Optional.ofNullable(latest.get(canvasId));
        }

        @Override
        public Optional<CanvasSnapshot> findByVersion(Id canvasId, long version) {
            for (int index = saved.size() - 1; index >= 0; index--) {
                if (saved.get(index).canvas().version() == version) {
                    return Optional.of(saved.get(index));
                }
            }
            return Optional.empty();
        }

        @Override
        public List<CanvasSnapshotMeta> list(Id canvasId, int limit) {
            List<CanvasSnapshotMeta> metas = new ArrayList<>();
            for (int index = saved.size() - 1; index >= 0 && metas.size() < limit; index--) {
                metas.add(new CanvasSnapshotMeta(canvasId, saved.get(index).canvas().version(),
                        savedAt.get(index)));
            }
            return List.copyOf(metas);
        }

        @Override
        public void prune(Id canvasId, int keep) {
            pruned.add(keep);
            while (saved.size() > keep) {
                saved.removeFirst();
                savedAt.removeFirst();
            }
        }
    }

    private static final class FakeLeaseRepository implements CanvasEditLeaseRepository {

        private final Map<String, LeaseRecord> leases = new HashMap<>();

        void store(LeaseRecord lease) {
            leases.put(lease.canvasId().value() + "/" + lease.nodeId().value(), lease);
        }

        @Override
        public Optional<LeaseRecord> find(Id canvasId, Id nodeId) {
            return Optional.ofNullable(leases.get(canvasId.value() + "/" + nodeId.value()));
        }

        @Override
        public Optional<LeaseRecord> findByToken(String token) {
            return leases.values().stream().filter(lease -> token.equals(lease.token())).findFirst();
        }

        @Override
        public List<LeaseRecord> findByCanvas(Id canvasId) {
            return leases.values().stream().filter(lease -> lease.canvasId().equals(canvasId)).toList();
        }

        @Override
        public void save(LeaseRecord lease) {
            store(lease);
        }

        @Override
        public void delete(Id canvasId, Id nodeId) {
            leases.remove(canvasId.value() + "/" + nodeId.value());
        }

        @Override
        public boolean tryGrant(LeaseRecord lease, Instant now) {
            LeaseRecord current = leases.get(lease.canvasId().value() + "/" + lease.nodeId().value());
            if (current != null && current.activeAt(now) && !current.holder().equals(lease.holder())) {
                return false;
            }
            store(lease);
            return true;
        }

        @Override
        public boolean tryRenew(LeaseRecord lease, Instant now) {
            LeaseRecord current = leases.get(lease.canvasId().value() + "/" + lease.nodeId().value());
            if (current == null || !current.activeAt(now) || !current.holder().equals(lease.holder())
                    || !lease.token().equals(current.token())) {
                return false;
            }
            store(lease);
            return true;
        }

        @Override
        public boolean tryRelease(Id canvasId, Id nodeId, String holder, String token) {
            LeaseRecord current = leases.get(canvasId.value() + "/" + nodeId.value());
            if (current == null || !current.holder().equals(holder) || !current.token().equals(token)) {
                return false;
            }
            leases.remove(canvasId.value() + "/" + nodeId.value());
            return true;
        }
    }
}
