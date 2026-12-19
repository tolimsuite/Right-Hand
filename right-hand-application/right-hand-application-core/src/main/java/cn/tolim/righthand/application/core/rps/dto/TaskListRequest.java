package cn.tolim.righthand.application.core.rps.dto;

import lombok.Data;

@Data
public class TaskListRequest {
    private Integer pageNum;

    private Integer pageSize;

    private Long projectId;

    private String taskType;

    private String status;
}
