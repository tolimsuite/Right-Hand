package cn.tolim.righthand.application.core.rps.queue;

import jakarta.annotation.PreDestroy;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class LocalTaskDispatchExecutor implements TaskDispatchExecutor {
    public static final String MODE = "LOCAL";

    @Value("${right-hand.taskq.local-executor.core-size:6}")
    private int coreSize;

    @Value("${right-hand.taskq.local-executor.max-size:12}")
    private int maxSize;

    @Value("${right-hand.taskq.local-executor.queue-capacity:100}")
    private int queueCapacity;

    @Autowired
    private LocalJobRegistry localJobRegistry;

    private volatile ExecutorService executor;

    private ExecutorService getExecutor() {
        ExecutorService exec = executor;
        if (exec != null) {
            return exec;
        }
        synchronized (this) {
            if (executor == null) {
                int core = coreSize > 0 ? coreSize : 6;
                int max = Math.max(maxSize, core);
                int cap = queueCapacity > 0 ? queueCapacity : 100;
                executor = new ThreadPoolExecutor(
                        core,
                        max,
                        60L,
                        TimeUnit.SECONDS,
                        new LinkedBlockingQueue<>(cap),
                        r -> {
                            Thread t = new Thread(r, "taskq-local-worker");
                            t.setDaemon(true);
                            return t;
                        },
                        new ThreadPoolExecutor.AbortPolicy());
                log.info("本地派发线程池初始化: core={}, max={}, queueCap={}", core, max, cap);
            }
            return executor;
        }
    }

    @PreDestroy
    public void destroy() {
        if (executor != null) {
            executor.shutdownNow();
        }
    }

    @Override
    public String dispatchMode() {
        return MODE;
    }

    @Override
    public boolean saturated() {
        ExecutorService exec = executor;
        if (!(exec instanceof ThreadPoolExecutor)) {
            return false;
        }
        ThreadPoolExecutor tpe = (ThreadPoolExecutor) exec;
        return tpe.getActiveCount() >= tpe.getMaximumPoolSize()
                && tpe.getQueue().remainingCapacity() == 0;
    }

    @Override
    public boolean dispatch(QueuedTaskContext ctx) {
        Long taskId = ctx.getTaskId();
        Runnable job = localJobRegistry.take(taskId, ctx.getDispatchToken());
        if (job == null) {
            log.warn("排队放行-本地job缺失(可能重启丢失内存态), 派发失败: taskId={}", taskId);
            return false;
        }
        try {
            getExecutor().execute(job);
            log.info("排队放行-本地任务已提交线程池: taskId={}", taskId);
            return true;
        } catch (java.util.concurrent.RejectedExecutionException rex) {
            log.warn("排队放行-本地线程池已满, 任务重新入队等待下一拍(请检查 全局并发上限 是否超过本地池容量): taskId={}", taskId);
            localJobRegistry.register(taskId, ctx.getDispatchToken(), job);
            throw new TaskDispatchRetryableException("本地线程池已满");
        } catch (Exception e) {
            log.error("排队放行-本地任务提交失败: taskId={}", taskId, e);
            return false;
        }
    }
}
