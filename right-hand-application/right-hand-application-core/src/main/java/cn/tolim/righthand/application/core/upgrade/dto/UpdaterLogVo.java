package cn.tolim.righthand.application.core.upgrade.dto;

import java.util.List;
import lombok.Data;

@Data
public class UpdaterLogVo {

    private String logFile;

    private List<String> lines;

    private String message;
}
