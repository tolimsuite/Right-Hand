package cn.tolim.righthand.application.core.platform.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.util.Date;
import lombok.Data;

@Data
@TableName("right_hand_error_log")
public class RightHandErrorLog implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String taskId;

    private String providerCode;

    private String modelCode;

    private Integer httpStatus;

    private String rawMessage;

    private Long matchedRuleId;

    private String matchedErrorCode;

    private Integer occurrenceCount;

    private String sampleHash;

    private Date firstSeen;

    private Date lastSeen;
}
