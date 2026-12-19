package cn.tolim.righthand.application.core.project.dto;

import lombok.Data;

@Data
public class UserProjectQueryRequest {

    private String projectName;

    private String projectType;

    private Integer status;

    private Integer pageNum;

    private Integer pageSize;
}
