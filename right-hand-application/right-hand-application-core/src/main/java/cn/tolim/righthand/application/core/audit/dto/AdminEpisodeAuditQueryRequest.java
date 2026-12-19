package cn.tolim.righthand.application.core.audit.dto;

import lombok.Data;

@Data
public class AdminEpisodeAuditQueryRequest {

    private Long projectId;

    private String comicTitle;

    private Long userId;

    private Integer status;
}
