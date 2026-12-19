package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.util.Date;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_seo_submission")
public class RightHandSeoSubmission extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long pageId;
    private String provider;
    private String channel;
    private String submitStatus;
    private String submittedHash;
    private Integer attemptCount;
    private Date nextRetryTime;
    private Date lastAttemptTime;
    private Date acceptedTime;
    private Integer lastHttpStatus;
    private String lastErrorCode;
    private String lastErrorMessage;
    private Integer providerRemain;
    private String delFlag;
}
