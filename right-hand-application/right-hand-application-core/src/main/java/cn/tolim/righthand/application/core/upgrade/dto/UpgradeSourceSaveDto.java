package cn.tolim.righthand.application.core.upgrade.dto;

import lombok.Data;

@Data
public class UpgradeSourceSaveDto {

    private String manifestUrl;

    private String updaterDownloadUrl;

    private String updaterHealthFile;

    private String updaterTaskFile;

    private String releaseChannel;

    private Integer keepBackups;

    private String backupDir;
}
