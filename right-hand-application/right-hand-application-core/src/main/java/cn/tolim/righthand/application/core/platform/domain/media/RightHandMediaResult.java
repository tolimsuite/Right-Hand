package cn.tolim.righthand.application.core.platform.domain.media;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serial;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_media_result")
public class RightHandMediaResult extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 1L;

    @TableId(value = "id")
    private Long id;

    private Long taskId;

    private Integer resultIndex;

    private String mediaType;

    @MediaUrl
    private String originUrl;

    @MediaUrl
    private String ossUrl;

    private String mimeType;

    private Long fileSize;

    private String metadataJson;

    private Integer durationSeconds;
}
