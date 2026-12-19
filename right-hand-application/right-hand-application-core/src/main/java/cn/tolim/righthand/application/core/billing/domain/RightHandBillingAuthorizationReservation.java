package cn.tolim.righthand.application.core.billing.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "right_hand_billing_authorization_reservation", excludeProperty = "remark")
public class RightHandBillingAuthorizationReservation extends BaseEntity implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long authorizationId;
    private Long authorizationRevision;
    private Long runtimeRunId;
    private Long runtimeStepId;
    private String stableStepKey;
    private Long approvalId;
    private Integer attemptNo;
    private String operationKind;
    private String logicalCallKey;
    private String requestDigest;
    private String quoteId;
    private String quoteDigest;
    private Date quoteExpiresAt;
    private Long mediaTaskId;
    private String billingTraceId;
    private BigDecimal quotedUpperBound;
    private BigDecimal reservedAmount;
    private BigDecimal walletFrozenAmount;
    private BigDecimal settledAmount;
    private BigDecimal releasedAmount;
    private BigDecimal walletRefundedAmount;
    private String state;
    private String settlementKey;
    private Long revision;
    private String delFlag;
}
