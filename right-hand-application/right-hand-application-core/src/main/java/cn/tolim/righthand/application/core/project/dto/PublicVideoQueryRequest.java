package cn.tolim.righthand.application.core.project.dto;

import lombok.Data;

@Data
public class PublicVideoQueryRequest {

    private String projectName;

    private String projectType;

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
