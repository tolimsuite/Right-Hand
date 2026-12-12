package cn.tolim.righthand.request.config;

import cn.tolim.righthand.communal.retry.BackoffPolicy;
import cn.tolim.righthand.task.worker.RetryPromoter;
import cn.tolim.righthand.task.worker.TaskRecoveryService;
import cn.tolim.righthand.task.worker.TaskWorker;
import cn.tolim.righthand.task.worker.WorkerRuntime;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WorkerConfigurationTest {

    private final WorkerConfiguration configuration = new WorkerConfiguration();

    @Test
    void runtimeTicksTheWorkerAndMaintenanceWithTheConfiguredBatch() throws InterruptedException {
        TaskWorker worker = mock(TaskWorker.class);
        RetryPromoter promoter = mock(RetryPromoter.class);
        TaskRecoveryService recovery = mock(TaskRecoveryService.class);
        CountDownLatch ticked = new CountDownLatch(1);
        when(worker.runOnce()).thenAnswer(invocation -> {
            ticked.countDown();
            return Optional.empty();
        });

        WorkerRuntime runtime = configuration.workerRuntime(worker, promoter, recovery, Duration.ofMillis(10),
                Duration.ofMillis(20), 7);
        runtime.start();
        try {
            assertTrue(ticked.await(2, TimeUnit.SECONDS));
            verify(promoter, timeout(2000)).promote(7);
            verify(recovery, timeout(2000)).recoverStale();
        } finally {
            runtime.close();
        }
    }

    @Test
    void backoffStartsAtHalfASecondAndCapsAtThirtySeconds() {
        BackoffPolicy backoff = configuration.backoffPolicy();

        assertEquals(Duration.ofMillis(500), backoff.delay(1));
        assertEquals(Duration.ofSeconds(1), backoff.delay(2));
        assertEquals(Duration.ofSeconds(30), backoff.delay(100));
    }
}
