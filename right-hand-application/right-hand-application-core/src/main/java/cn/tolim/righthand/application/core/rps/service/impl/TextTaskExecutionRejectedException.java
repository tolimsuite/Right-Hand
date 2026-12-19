package cn.tolim.righthand.application.core.rps.service.impl;

import cn.tolim.righthand.application.core.rps.queue.BatchTaskExecutionRejectedException;

public final class TextTaskExecutionRejectedException extends BatchTaskExecutionRejectedException {
    private static final long serialVersionUID = 1L;

    public TextTaskExecutionRejectedException() {
        super();
    }

    static TextTaskExecutionRejectedException find(Throwable error) {
        Throwable current = error;
        while (current != null) {
            if (current instanceof TextTaskExecutionRejectedException rejected) {
                return rejected;
            }
            current = current.getCause();
        }
        return null;
    }
}
