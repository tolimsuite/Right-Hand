package cn.tolim.righthand.application.core.upgrade.dto;

import lombok.Data;

@Data
public class OfficialAssetsStatusVo {

    private boolean initialized;

    private long fileCount;

    private long totalBytes;

    private String targetDirectory;

    private String recommendedArchiveName;

    private long maxUploadBytes;

    private String manualCommand;

    private String message;
}
