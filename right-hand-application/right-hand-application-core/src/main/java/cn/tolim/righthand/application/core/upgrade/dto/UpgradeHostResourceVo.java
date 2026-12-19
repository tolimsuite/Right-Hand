package cn.tolim.righthand.application.core.upgrade.dto;

import lombok.Data;

@Data
public class UpgradeHostResourceVo {

    private Integer cpuCores;

    private Long totalMemoryBytes;

    private Integer warningCpuCores;

    private Long warningMemoryBytes;

    private boolean detected;

    private boolean onlineUpgradeRisk;
}
