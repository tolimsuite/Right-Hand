package com.righthand.assistant.service.stream;

import com.righthand.assistant.service.run.AssistantRunView;

public interface AssistantStreamSink {
    void start(long runId, long sessionId);

    void delta(long runId, String delta);

    void done(AssistantRunView run);

    void complete();

    default boolean isClosed() {
        return false;
    }
}
