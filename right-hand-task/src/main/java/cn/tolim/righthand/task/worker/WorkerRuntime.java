package cn.tolim.righthand.task.worker;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

public final class WorkerRuntime {

    private static final Logger LOGGER = System.getLogger(WorkerRuntime.class.getName());
    private static final Duration CLOSE_TIMEOUT = Duration.ofSeconds(1);
    private static final String WORKER_THREAD = "task-worker";
    private static final String MAINTENANCE_THREAD = "task-worker-maintenance";

    private final Supplier<Optional<TaskWorkerOutcome>> workerTick;
    private final Runnable retryTick;
    private final Runnable recoveryTick;
    private final Duration workerIdle;
    private final Duration maintenanceInterval;
    private final ScheduledExecutorService maintenance = Executors.newSingleThreadScheduledExecutor(
            runnable -> {
                Thread thread = new Thread(runnable, MAINTENANCE_THREAD);
                thread.setDaemon(true);
                return thread;
            });
    private final AtomicBoolean started = new AtomicBoolean();
    private final AtomicReference<Throwable> lastFailure = new AtomicReference<>();
    private volatile boolean running;
    private volatile Thread workerThread;

    public WorkerRuntime(Supplier<Optional<TaskWorkerOutcome>> workerTick, Runnable retryTick, Runnable recoveryTick,
                         Duration workerIdle, Duration maintenanceInterval) {
        this.workerTick = Validate.notNull(workerTick, "workerTick");
        this.retryTick = Validate.notNull(retryTick, "retryTick");
        this.recoveryTick = Validate.notNull(recoveryTick, "recoveryTick");
        this.workerIdle = atLeastOneMillisecond(workerIdle, "workerIdle");
        this.maintenanceInterval = atLeastOneMillisecond(maintenanceInterval, "maintenanceInterval");
    }

    public void start() {
        if (!started.compareAndSet(false, true)) {
            return;
        }
        running = true;
        maintenance.scheduleWithFixedDelay(this::maintain, maintenanceInterval.toMillis(),
                maintenanceInterval.toMillis(), TimeUnit.MILLISECONDS);
        Thread thread = new Thread(this::runWorkerLoop, WORKER_THREAD);
        thread.setDaemon(true);
        workerThread = thread;
        thread.start();
    }

    public void close() {
        running = false;
        maintenance.shutdownNow();
        Thread thread = workerThread;
        if (thread != null) {
            thread.interrupt();
        }
        try {
            maintenance.awaitTermination(CLOSE_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
            if (thread != null) {
                thread.join(CLOSE_TIMEOUT.toMillis());
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    public Optional<Throwable> lastFailure() {
        return Optional.ofNullable(lastFailure.get());
    }

    private void runWorkerLoop() {
        while (running) {
            try {
                if (workerTick.get().isEmpty()) {
                    idle();
                }
            } catch (RuntimeException failure) {
                recordFailure("Task worker tick failed; the worker continues", failure);
                idle();
            }
        }
    }

    private void maintain() {
        runGuarded("Task retry promotion failed; the maintenance loop continues", retryTick);
        runGuarded("Task stale recovery failed; the maintenance loop continues", recoveryTick);
    }

    private void runGuarded(String message, Runnable tick) {
        try {
            tick.run();
        } catch (RuntimeException failure) {
            recordFailure(message, failure);
        }
    }

    private void idle() {
        try {
            Thread.sleep(workerIdle.toMillis(), workerIdle.toNanosPart() % 1_000_000);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private void recordFailure(String message, RuntimeException failure) {
        lastFailure.set(failure);
        LOGGER.log(Level.ERROR, message, failure);
    }

    private static Duration atLeastOneMillisecond(Duration duration, String name) {
        Validate.notNull(duration, name);
        Validate.isTrue(duration.toMillis() >= 1, CommunalErrorCode.INVALID_ARGUMENT, name);
        return duration;
    }
}
