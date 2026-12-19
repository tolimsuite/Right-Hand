package cn.tolim.righthand.application.core.audit.dto;

import lombok.Data;

@Data
public class AdminProjectAuditQueryRequest {

    private String projectName;

    private String projectType;

    private Long userId;

    private Integer status;
}
