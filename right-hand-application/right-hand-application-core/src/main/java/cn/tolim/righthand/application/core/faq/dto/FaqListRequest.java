package cn.tolim.righthand.application.core.faq.dto;

import lombok.Data;

@Data
public class FaqListRequest {
    private Integer pageNum;

    private Integer pageSize;

    private String category;

    private String keyword;
}
