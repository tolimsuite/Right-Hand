package cn.tolim.righthand.application.core.publish.dto;

import lombok.Data;

@Data
public class AdminWhitelistQueryRequest {

    private String keyword;

    private Integer pageNum;

    private Integer pageSize;

    public int resolvePageNum() {
        return pageNum == null || pageNum < 1 ? 1 : pageNum;
    }

    public int resolvePageSize() {
        if (pageSize == null || pageSize < 1) {
            return 10;
        }
        return Math.min(pageSize, 100);
    }
}
