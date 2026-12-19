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
@TableName(value = "right_hand_billing_authorization", excludeProperty = "remark")
public class RightHandBillingAuthorization extends BaseEntity implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long payerUserId;
    private Long runtimeRunId;
    private BigDecimal approvedTotal;
    private BigDecimal reservedAmount;
    private BigDecimal settledAmount;
    private String currencyUnit;
    private Integer precisionScale;
    private String status;

    private Long revision;

    private Long stateRevision;

    private String policyDigest;
    private Date expiresAt;
    private String delFlag;
}
