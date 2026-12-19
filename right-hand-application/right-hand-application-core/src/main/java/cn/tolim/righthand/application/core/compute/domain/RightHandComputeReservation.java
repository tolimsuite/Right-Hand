package cn.tolim.righthand.application.core.compute.domain;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.util.Date;
import lombok.Data;

@Data
@TableName("right_hand_compute_reservation")
public class RightHandComputeReservation {
    @TableId
    private String requestKey;

    private String requestDigest;
    private String nodeKey;
    private String taskKey;
    private String projectKey;
    private Long configRevision;
    private String engine;
    private String taskKind;
    private Long cpuMillis;
    private Long memoryBytes;
    private Long scratchBytes;
    private String state;
    private String workerJobId;
    private String terminalReceiptDigest;

    @TableField(exist = false)
    private Long queuePosition;

    private Date createTime;
    private Date updateTime;
}
