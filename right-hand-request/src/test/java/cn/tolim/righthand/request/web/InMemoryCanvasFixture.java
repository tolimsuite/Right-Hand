package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasOperationApplier;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.Operation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

final class InMemoryCanvasFixture implements CanvasRepository, CanvasOperationApplier {

    private final Map<Id, Canvas> canvases = new ConcurrentHashMap<>();
    private final List<List<Operation>> applied = new ArrayList<>();

    @Override
    public Optional<Canvas> findById(Id canvasId) {
        return Optional.ofNullable(canvases.get(canvasId));
    }

    @Override
    public void save(Canvas canvas, long expectedVersion) {
        canvases.put(canvas.id(), canvas);
    }

    @Override
    public void apply(List<Operation> operations) {
        applied.add(operations);
    }

    void store(Canvas canvas) {
        canvases.put(canvas.id(), canvas);
    }

    List<List<Operation>> applied() {
        return applied;
    }
}
