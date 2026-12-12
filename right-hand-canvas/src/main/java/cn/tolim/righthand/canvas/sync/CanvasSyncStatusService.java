package cn.tolim.righthand.canvas.sync;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.CanvasEditLeaseRepository;
import cn.tolim.righthand.domain.canvas.LeaseRecord;
import cn.tolim.righthand.domain.task.TaskRepository;

import java.time.Clock;
import java.util.Comparator;
import java.util.List;

public final class CanvasSyncStatusService {

    private final CanvasEditLeaseRepository leaseRepository;
    private final TaskRepository taskRepository;
    private final Clock clock;

    public CanvasSyncStatusService(CanvasEditLeaseRepository leaseRepository, TaskRepository taskRepository) {
        this(leaseRepository, taskRepository, Clock.systemUTC());
    }

    CanvasSyncStatusService(CanvasEditLeaseRepository leaseRepository, TaskRepository taskRepository, Clock clock) {
        this.leaseRepository = Validate.notNull(leaseRepository, "leaseRepository");
        this.taskRepository = Validate.notNull(taskRepository, "taskRepository");
        this.clock = Validate.notNull(clock, "clock");
    }

    public SyncStatus status(Id canvasId) {
        Id canvas = Validate.notNull(canvasId, "canvasId");
        List<LeaseRecord> leases = leaseRepository.findByCanvas(canvas).stream()
                .filter(lease -> lease.activeAt(clock.instant()))
                .sorted(Comparator.comparing(lease -> lease.nodeId().value()))
                .toList();
        return new SyncStatus(leases, taskRepository.findActiveByCanvas(canvas).size());
    }

    public record SyncStatus(List<LeaseRecord> leases, int activeTasks) {

        public SyncStatus {
            leases = List.copyOf(Validate.notNull(leases, "leases"));
            Validate.range(activeTasks, "activeTasks", 0, Integer.MAX_VALUE);
        }
    }
}
