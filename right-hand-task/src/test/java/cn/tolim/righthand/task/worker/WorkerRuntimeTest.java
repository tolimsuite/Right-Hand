package cn.tolim.righthand.task.worker;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkerRuntimeTest {

    private static final Duration WORKER_IDLE = Duration.ofMillis(10);
    private static final Duration MAINTENANCE_INTERVAL = Duration.ofMillis(20);
    private static final Runnable NO_OP = () -> {
    };
    private static final Supplier<Optional<TaskWorkerOutcome>> EMPTY_TICK = Optional::empty;

    @Test
    void pollsTheWorkerUntilClosed() throws InterruptedException {
        AtomicInteger ticks = new AtomicInteger();
        CountDownLatch polled = new CountDownLatch(3);
        WorkerRuntime runtime = new WorkerRuntime(() -> {
            ticks.incrementAndGet();
            polled.countDown();
            return Optional.empty();
        }, NO_OP, NO_OP, WORKER_IDLE, MAINTENANCE_INTERVAL);

        runtime.start();
        try {
            assertTrue(polled.await(2, TimeUnit.SECONDS));
        } finally {
            runtime.close();
        }
        assertTrue(ticks.get() >= 3);
    }

    @Test
    void continuesImmediatelyWhileOutcomesKeepArriving() throws InterruptedException {
        TaskWorkerOutcome outcome = new TaskWorkerOutcome(TaskWorkerOutcome.State.SUCCEEDED, Id.generate(), null);
        CountDownLatch processed = new CountDownLatch(5);
        WorkerRuntime runtime = new WorkerRuntime(() -> {
            processed.countDown();
            return Optional.of(outcome);
        }, NO_OP, NO_OP, Duration.ofSeconds(5), MAINTENANCE_INTERVAL);

        runtime.start();
        try {
            assertTrue(processed.await(1, TimeUnit.SECONDS));
        } finally {
            runtime.close();
        }
    }

    @Test
    void recordsTickFailuresAndKeepsRunning() throws InterruptedException {
        CountDownLatch failures = new CountDownLatch(2);
        WorkerRuntime runtime = new WorkerRuntime(() -> {
            failures.countDown();
            throw new IllegalStateException("agent unavailable");
        }, NO_OP, NO_OP, WORKER_IDLE, MAINTENANCE_INTERVAL);

        runtime.start();
        try {
            assertTrue(failures.await(2, TimeUnit.SECONDS));
        } finally {
            runtime.close();
        }
        IllegalStateException failure = assertInstanceOf(IllegalStateException.class, runtime.lastFailure().orElseThrow());
        assertEquals("agent unavailable", failure.getMessage());
    }

    @Test
    void stopsTheWorkerThreadOnClose() throws InterruptedException {
        AtomicReference<Thread> tickThread = new AtomicReference<>();
        CountDownLatch ticked = new CountDownLatch(1);
        WorkerRuntime runtime = new WorkerRuntime(() -> {
            tickThread.set(Thread.currentThread());
            ticked.countDown();
            return Optional.empty();
        }, NO_OP, NO_OP, WORKER_IDLE, MAINTENANCE_INTERVAL);

        runtime.start();
        try {
            assertTrue(ticked.await(2, TimeUnit.SECONDS));
            Thread worker = tickThread.get();
            assertTrue(worker.isAlive());
            assertTrue(worker.isDaemon());

            runtime.close();

            assertFalse(worker.isAlive());
        } finally {
            runtime.close();
        }
    }

    @Test
    void runsRetryAndRecoveryMaintenanceTicks() throws InterruptedException {
        CountDownLatch retries = new CountDownLatch(2);
        CountDownLatch recoveries = new CountDownLatch(2);
        WorkerRuntime runtime = new WorkerRuntime(EMPTY_TICK, retries::countDown, recoveries::countDown,
                Duration.ofSeconds(5), MAINTENANCE_INTERVAL);

        runtime.start();
        try {
            assertTrue(retries.await(2, TimeUnit.SECONDS));
            assertTrue(recoveries.await(2, TimeUnit.SECONDS));
        } finally {
            runtime.close();
        }
    }

    @Test
    void keepsRecoveringWhenRetryPromotionFails() throws InterruptedException {
        CountDownLatch recovered = new CountDownLatch(1);
        WorkerRuntime runtime = new WorkerRuntime(EMPTY_TICK, () -> {
            throw new IllegalStateException("redis unavailable");
        }, recovered::countDown, Duration.ofSeconds(5), MAINTENANCE_INTERVAL);

        runtime.start();
        try {
            assertTrue(recovered.await(2, TimeUnit.SECONDS));
        } finally {
            runtime.close();
        }
        assertEquals("redis unavailable", runtime.lastFailure().orElseThrow().getMessage());
    }

    @Test
    void rejectsInvalidConfiguration() {
        assertThrows(BizException.class,
                () -> new WorkerRuntime(null, NO_OP, NO_OP, WORKER_IDLE, MAINTENANCE_INTERVAL));
        assertThrows(BizException.class,
                () -> new WorkerRuntime(EMPTY_TICK, null, NO_OP, WORKER_IDLE, MAINTENANCE_INTERVAL));
        assertThrows(BizException.class,
                () -> new WorkerRuntime(EMPTY_TICK, NO_OP, null, WORKER_IDLE, MAINTENANCE_INTERVAL));
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new WorkerRuntime(EMPTY_TICK, NO_OP, NO_OP, Duration.ofMillis(-1), MAINTENANCE_INTERVAL))
                .errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new WorkerRuntime(EMPTY_TICK, NO_OP, NO_OP, Duration.ofNanos(999_999), MAINTENANCE_INTERVAL))
                .errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new WorkerRuntime(EMPTY_TICK, NO_OP, NO_OP, WORKER_IDLE, Duration.ZERO)).errorCode());
    }
}
