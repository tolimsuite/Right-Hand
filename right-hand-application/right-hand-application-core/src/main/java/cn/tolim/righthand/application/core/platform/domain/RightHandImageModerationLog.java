package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@TableName(value = "right_hand_image_moderation_log")
public class RightHandImageModerationLog extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String bizSource;

    private String fileUrl;

    private String fileMd5;

    private String suggestion;

    private String label;

    private String subLabel;

    private Integer score;

    private String status;

    private String requestId;

    private String errorMessage;

    private Long elapsedMs;
}
