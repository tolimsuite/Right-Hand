package cn.tolim.righthand.application.core.discovery.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Date;
import lombok.Data;

@Data
@Schema(description = "发现内容审核操作记录")
public class DiscoveryReviewLogVO {
    private String action;
    private String beforeStatus;
    private String afterStatus;
    private String reason;
    private String operatorType;
    private String operatorName;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;
}
