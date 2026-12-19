package cn.tolim.righthand.application.core.platform.domain.media;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

@Data
@TableName("right_hand_official_audio_resource")
public class RightHandOfficialAudioResource {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long providerId;
    private Long userId;
    private String resourceKind;
    private String resourceId;
    private String purpose;
    private java.util.Date createTime;
}
