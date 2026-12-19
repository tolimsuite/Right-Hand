package cn.tolim.righthand.application.core.audit.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.util.Date;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class AuditRecordVO {

    private Long id;

    private String targetType;

    private String targetTypeDesc;

    private String bizType;

    private String bizTypeDesc;

    private Long targetId;

    private Long ownerUserId;

    private Integer action;

    private String actionDesc;

    private Integer beforeStatus;

    private Integer afterStatus;

    private String auditReason;

    private String operator;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;
}
