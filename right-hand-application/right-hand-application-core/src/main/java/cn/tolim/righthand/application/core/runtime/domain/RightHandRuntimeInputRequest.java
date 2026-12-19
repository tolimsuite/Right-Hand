package cn.tolim.righthand.application.core.runtime.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.util.Date;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_runtime_input_request")
public class RightHandRuntimeInputRequest extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long runId;
    private String requestKey;
    private Integer roundNo;
    private String schemaDigest;
    private String contextDigest;
    private Long planRevision;
    private String status;
    private String questionBundleJson;
    private String acceptedAnswersJson;
    private String acceptedDigest;
    private String acceptedKey;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Date suspendedAt;

    private Date expiresAt;
}
