package cn.tolim.righthand.application.core.upgrade.dto;

import java.util.Map;
import lombok.Data;

@Data
public class UpdaterLastTaskVo {

    private String taskId;

    private String action;

    private String state;

    private String message;

    private Integer progress;

    private String phase;

    private String startedAt;

    private String updatedAt;

    private String finishedAt;

    private boolean cancellable;

    private boolean cancelRequested;

    private Map<String, DeploymentCheckVo> checks;
}
