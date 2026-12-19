package cn.tolim.righthand.application.core.audit.dto;

import lombok.Data;

@Data
public class AdminAuditRecordQueryRequest {

    private String targetType;

    private Long targetId;

    private Long ownerUserId;

    private Integer action;
}
