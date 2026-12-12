package cn.tolim.righthand.canvas.sync;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.domain.canvas.CanvasEditLeaseRepository;
import cn.tolim.righthand.domain.canvas.LeaseRecord;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.domain.task.TaskSearchCriteria;
import cn.tolim.righthand.domain.task.TaskStatusSummary;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CanvasSyncStatusServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");

    private final Id canvasId = Id.generate();
    private final InMemoryLeaseRepository leaseRepository = new InMemoryLeaseRepository();
    private final InMemoryTaskRepository taskRepository = new InMemoryTaskRepository();
    private final CanvasSyncStatusService service = new CanvasSyncStatusService(leaseRepository, taskRepository,
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void reportsActiveLeasesAndActiveTasks() {
        leaseRepository.save(new LeaseRecord(canvasId, Id.generate(), "session-a", null, NOW.plusSeconds(30)));
        leaseRepository.save(new LeaseRecord(canvasId, Id.generate(), "session-b", null, NOW.plusSeconds(30)));
        taskRepository.active.add(task(canvasId));
        taskRepository.active.add(task(canvasId));

        CanvasSyncStatusService.SyncStatus status = service.status(canvasId);

        assertEquals(2, status.leases().size());
        assertEquals(2, status.activeTasks());
    }

    @Test
    void dropsExpiredLeases() {
        leaseRepository.save(new LeaseRecord(canvasId, Id.generate(), "session-a", null, NOW));
        leaseRepository.save(new LeaseRecord(canvasId, Id.generate(), "session-b", null, NOW.plusSeconds(1)));

        CanvasSyncStatusService.SyncStatus status = service.status(canvasId);

        assertEquals(List.of("session-b"), status.leases().stream().map(LeaseRecord::holder).toList());
        assertEquals(0, status.activeTasks());
    }

    @Test
    void sortsLeasesByNodeId() {
        Id first = Id.of("11111111-1111-1111-1111-111111111111");
        Id second = Id.of("22222222-2222-2222-2222-222222222222");
        leaseRepository.save(new LeaseRecord(canvasId, second, "session-b", null, NOW.plusSeconds(30)));
        leaseRepository.save(new LeaseRecord(canvasId, first, "session-a", null, NOW.plusSeconds(30)));

        assertEquals(List.of(first, second),
                service.status(canvasId).leases().stream().map(LeaseRecord::nodeId).toList());
    }

    private static Task task(Id canvasId) {
        return new Task(Id.generate(), canvasId, 0, "prompt", null, null, Map.of(),
                TaskStatus.PENDING, null, null, 0, NOW);
    }

    private static final class InMemoryLeaseRepository implements CanvasEditLeaseRepository {

        private final Map<String, LeaseRecord> leases = new HashMap<>();

        @Override
        public Optional<LeaseRecord> find(Id canvasId, Id nodeId) {
            return Optional.ofNullable(leases.get(key(canvasId, nodeId)));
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
            leases.put(key(lease.canvasId(), lease.nodeId()), lease);
        }

        @Override
        public void delete(Id canvasId, Id nodeId) {
            leases.remove(key(canvasId, nodeId));
        }

        @Override
        public boolean tryGrant(LeaseRecord lease, Instant now) {
            LeaseRecord current = leases.get(key(lease.canvasId(), lease.nodeId()));
            if (current != null && current.activeAt(now) && !current.holder().equals(lease.holder())) {
                return false;
            }
            leases.put(key(lease.canvasId(), lease.nodeId()), lease);
            return true;
        }

        @Override
        public boolean tryRenew(LeaseRecord lease, Instant now) {
            LeaseRecord current = leases.get(key(lease.canvasId(), lease.nodeId()));
            if (current == null || !current.activeAt(now) || !current.holder().equals(lease.holder())
                    || !lease.token().equals(current.token())) {
                return false;
            }
            leases.put(key(lease.canvasId(), lease.nodeId()), lease);
            return true;
        }

        @Override
        public boolean tryRelease(Id canvasId, Id nodeId, String holder, String token) {
            LeaseRecord current = leases.get(key(canvasId, nodeId));
            if (current == null || !current.holder().equals(holder) || !current.token().equals(token)) {
                return false;
            }
            leases.remove(key(canvasId, nodeId));
            return true;
        }

        private static String key(Id canvasId, Id nodeId) {
            return canvasId.value() + "/" + nodeId.value();
        }
    }

    private static final class InMemoryTaskRepository implements TaskRepository {

        private final List<Task> active = new ArrayList<>();

        @Override
        public Optional<Task> findById(Id taskId) {
            return active.stream().filter(task -> task.taskId().equals(taskId)).findFirst();
        }

        @Override
        public List<Task> findActiveByCanvas(Id canvasId) {
            return active.stream().filter(task -> task.canvasId().equals(canvasId)).toList();
        }

        @Override
        public PageResponse<Task> search(TaskSearchCriteria criteria, PageRequest page) {
            List<Task> found = findActiveByCanvas(criteria.canvasId());
            return PageResponse.of(found, found.size(), page);
        }

        @Override
        public TaskStatusSummary summarize(Id canvasId) {
            throw new AssertionError("summarize must not be called");
        }

        @Override
        public void save(Task task) {
            active.add(task);
        }
    }
}
