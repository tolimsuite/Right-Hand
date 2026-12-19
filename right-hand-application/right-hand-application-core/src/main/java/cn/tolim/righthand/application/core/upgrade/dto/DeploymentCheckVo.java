package cn.tolim.righthand.application.core.upgrade.dto;

import lombok.Data;

@Data
public class DeploymentCheckVo {

    private String status;

    private String message;

    private String suggestion;
}
