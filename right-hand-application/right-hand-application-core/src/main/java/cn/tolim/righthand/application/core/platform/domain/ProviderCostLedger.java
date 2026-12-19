package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.util.Date;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_provider_cost_ledger")
public class ProviderCostLedger extends BaseEntity {
    @TableId(type = IdType.AUTO)
    private Long id;

    private String eventKey;
    private Long providerId;
    private Long modelId;
    private Long taskId;
    private String modelCode;
    private String entryType;
    private BigDecimal amount;
    private BigDecimal balanceDelta;
    private String currency;
    private String precisionType;
    private String pricingVersion;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date occurredAt;

    private String detailJson;
}
