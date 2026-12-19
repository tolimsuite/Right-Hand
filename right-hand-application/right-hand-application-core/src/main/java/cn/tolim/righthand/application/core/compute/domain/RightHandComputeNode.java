package cn.tolim.righthand.application.core.compute.domain;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.util.Date;
import lombok.Data;

@Data
@TableName("right_hand_compute_node")
public class RightHandComputeNode {
    @TableId
    private String nodeKey;

    private String name;
    private String poolCode;
    private String draftConfigJson;
    private Long revision;
    private String activeConfigJson;
    private Long activeRevision;
    private String state;
    private String healthStatus;
    private Long healthGeneration;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String healthJson;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Date healthCheckedAt;

    private String draftWorkerId;
    private String draftCredentialCiphertext;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String verificationJson;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Date verifiedAt;

    private String createBy;
    private String updateBy;
    private Date createTime;
    private Date updateTime;
}
