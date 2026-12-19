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
@TableName("right_hand_runtime_run_step")
public class RightHandRuntimeRunStep extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long runId;
    private Integer stepIndex;
    private String stepKey;
    private String stepKind;
    private Long skillVersionId;
    private String toolCode;
    private String inputDigest;
    private Long mediaTaskId;
    private Long childRunId;
    private String stableStepId;
    private Long planRevision;
    private Integer planPosition;
    private Integer attemptNo;
    private String operationKind;
    private String idempotencyKey;
    private String inputArtifactRef;
    private String outputArtifactRef;
    private Long approvalId;
    private Long reservationId;
    private String retryClass;
    private String providerAcceptanceState;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String leaseOwner;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Date leaseUntil;

    private Long fencingToken;
    private String childRunKind;
    private String status;
    private String outputJson;
    private String errorMessage;
    private String delFlag;
}
