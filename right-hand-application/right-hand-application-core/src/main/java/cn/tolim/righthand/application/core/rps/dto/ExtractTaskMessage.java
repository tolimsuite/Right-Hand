package cn.tolim.righthand.application.core.rps.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExtractTaskMessage {
    private Long taskId;

    private Long projectId;

    private Long episodeId;

    private Long userId;

    private String modelCode;

    private String taskType;

    private String dispatchToken;
}
