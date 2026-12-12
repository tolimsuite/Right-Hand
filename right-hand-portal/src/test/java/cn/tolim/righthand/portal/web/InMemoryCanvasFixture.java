package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.ApplyResult;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasDocumentRepository;
import cn.tolim.righthand.domain.canvas.CanvasOperationApplier;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.canvas.OperationReceipt;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

final class InMemoryCanvasFixture implements CanvasRepository, CanvasDocumentRepository, CanvasOperationApplier {

    private final Map<Id, Canvas> canvases = new ConcurrentHashMap<>();
    private final Map<Id, CanvasDocument> documents = new ConcurrentHashMap<>();
    private final List<List<Operation>> applied = new ArrayList<>();
    private final List<String> editors = new ArrayList<>();
    private final List<Long> expectedVersions = new ArrayList<>();
    private boolean replayed;

    @Override
    public Optional<Canvas> findById(Id canvasId) {
        return Optional.ofNullable(canvases.get(canvasId));
    }

    @Override
    public List<Canvas> findAll(int limit, int offset) {
        return canvases.values().stream()
                .sorted(Comparator.comparing(canvas -> canvas.id().value()))
                .skip(offset)
                .limit(limit)
                .toList();
    }

    @Override
    public long count() {
        return canvases.size();
    }

    @Override
    public void save(Canvas canvas, long expectedVersion) {
        expectedVersions.add(expectedVersion);
        canvases.put(canvas.id(), canvas);
    }

    @Override
    public void delete(Id canvasId) {
        canvases.remove(canvasId);
        documents.remove(canvasId);
    }

    @Override
    public Optional<CanvasDocument> findByCanvasId(Id canvasId) {
        return Optional.ofNullable(documents.get(canvasId));
    }

    @Override
    public void save(Id canvasId, CanvasDocument document, long expectedVersion) {
        expectedVersions.add(expectedVersion);
        documents.put(canvasId, document);
    }

    @Override
    public ApplyResult apply(List<Operation> operations) {
        applied.add(operations);
        return new ApplyResult(replayed, operations.stream()
                .map(operation -> new OperationReceipt(operation.target().canvasId(), operation.idempotencyKey(),
                        operation.operationId(), "c".repeat(64),
                        Map.of("canvasVersion", operation.canvasVersion() + 1),
                        operation.canvasVersion(), Instant.parse("2026-12-11T00:00:00Z")))
                .toList());
    }

    @Override
    public ApplyResult apply(List<Operation> operations, String editor) {
        editors.add(editor);
        return apply(operations);
    }

    void store(Canvas canvas) {
        canvases.put(canvas.id(), canvas);
    }

    void store(Id canvasId, CanvasDocument document) {
        documents.put(canvasId, document);
    }

    void replay() {
        replayed = true;
    }

    List<List<Operation>> applied() {
        return applied;
    }

    List<String> editors() {
        return editors;
    }

    List<Long> expectedVersions() {
        return expectedVersions;
    }
}
