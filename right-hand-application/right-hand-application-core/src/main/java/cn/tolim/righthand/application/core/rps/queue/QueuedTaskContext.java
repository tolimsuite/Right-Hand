package cn.tolim.righthand.application.core.rps.queue;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QueuedTaskContext {
    private Long taskId;

    private Long projectId;

    private Long episodeId;

    private Long userId;

    private String modelCode;

    private String taskType;

    private String dispatchMode;

    private String dispatchToken;

    private String ownerInstanceId;

    private Long enqueueMillis;
}
