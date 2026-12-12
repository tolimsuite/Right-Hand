package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CanvasRepositoryTest {

    private final Canvas canvas = new Canvas(Id.generate(), 0, List.of(), List.of());
    private final CanvasRepository repository = new SingleCanvasRepository(canvas);

    @Test
    void existsReportsAStoredCanvas() {
        assertTrue(repository.exists(canvas.id()));
    }

    @Test
    void existsReportsAMissingCanvas() {
        assertFalse(repository.exists(Id.generate()));
    }

    private static final class SingleCanvasRepository implements CanvasRepository {

        private final Canvas canvas;

        private SingleCanvasRepository(Canvas canvas) {
            this.canvas = canvas;
        }

        @Override
        public Optional<Canvas> findById(Id canvasId) {
            return canvas.id().equals(canvasId) ? Optional.of(canvas) : Optional.empty();
        }

        @Override
        public List<Canvas> findAll(int limit, int offset) {
            throw new AssertionError("findAll must not be called");
        }

        @Override
        public long count() {
            throw new AssertionError("count must not be called");
        }

        @Override
        public void save(Canvas canvas, long expectedVersion) {
            throw new AssertionError("save must not be called");
        }

        @Override
        public void delete(Id canvasId) {
            throw new AssertionError("delete must not be called");
        }
    }
}
