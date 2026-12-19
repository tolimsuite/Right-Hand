package cn.tolim.righthand.application.core.compose.dto;

import java.util.List;
import lombok.Data;

@Data
public class ComposeAcceptResult {

    private String composeBatchId;

    private List<Long> audioRecordIds;

    private String status;
}
