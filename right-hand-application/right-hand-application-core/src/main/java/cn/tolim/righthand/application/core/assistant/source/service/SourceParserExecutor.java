package cn.tolim.righthand.application.core.assistant.source.service;

import cn.tolim.righthand.application.core.assistant.error.AssistantServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import jakarta.annotation.PreDestroy;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.stereotype.Component;

@Component
public final class SourceParserExecutor {
    private static final int TIMEOUT_SECONDS = 30;
    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(
            1,
            1,
            0,
            TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(1),
            task -> {
                Thread thread = new Thread(task, "assistant-source-parser");
                thread.setDaemon(true);
                return thread;
            },
            new ThreadPoolExecutor.AbortPolicy());

    public <T> T parse(Callable<T> parser) {
        Future<T> future;
        try {
            future = executor.submit(parser);
        } catch (RejectedExecutionException busy) {
            throw new AssistantServiceException(
                    503,
                    "SOURCE_PARSER_BUSY",
                    Messages.get("error.application_core.assistant.source.service.source_parser_executor.1"),
                    null);
        }
        try {
            return future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            throw new AssistantServiceException(
                    503,
                    "SOURCE_PARSER_INTERRUPTED",
                    Messages.get("error.application_core.assistant.source.service.source_parser_executor.2"),
                    null);
        } catch (TimeoutException timeout) {
            future.cancel(true);
            throw new AssistantServiceException(
                    422,
                    "SOURCE_PARSER_TIMEOUT",
                    Messages.get("error.application_core.assistant.source.service.source_parser_executor.3"),
                    null);
        } catch (ExecutionException failure) {
            if (failure.getCause() instanceof AssistantServiceException known) throw known;
            throw new AssistantServiceException(
                    422,
                    "SOURCE_PARSER_FAILED",
                    Messages.get("error.application_core.assistant.source.service.source_parser_executor.4"),
                    null);
        }
    }

    @PreDestroy
    public void close() {
        executor.shutdownNow();
    }
}
