package cn.tolim.righthand.application.core.upgrade.dto;

import lombok.Data;

@Data
public class UpdaterStatusVo {

    private String status;

    private String version;

    private Integer protocolVersion;

    private String serviceManager;

    private String latestVersion;

    private boolean hasUpdate;

    private String message;

    private boolean ready;

    private UpdaterLastTaskVo lastTask;

    private DeploymentConfigVo deploymentConfig;
}
