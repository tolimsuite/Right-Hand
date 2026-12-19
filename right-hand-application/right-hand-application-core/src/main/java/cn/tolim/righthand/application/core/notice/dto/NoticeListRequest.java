package cn.tolim.righthand.application.core.notice.dto;

import lombok.Data;

@Data
public class NoticeListRequest {
    private Integer pageNum;

    private Integer pageSize;

    private String noticeType;

    private String keyword;
}
