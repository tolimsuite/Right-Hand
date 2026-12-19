package cn.tolim.righthand.application.core.upgrade.dto;

import lombok.Data;

@Data
public class RollbackRequestDto {

    private String targetVersion;

    private String backupId;
}
