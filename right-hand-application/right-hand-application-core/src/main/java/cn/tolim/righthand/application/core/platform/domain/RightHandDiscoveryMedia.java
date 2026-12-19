package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.io.Serializable;
import java.util.Date;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@TableName("right_hand_discovery_media")
public class RightHandDiscoveryMedia extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String sourceType;

    private String mediaType;

    private String name;

    private String description;

    @MediaUrl
    private String coverUrl;

    @MediaUrl
    private String mediaUrl;

    @MediaUrl
    private String previewVideoUrl;

    private Integer mediaWidth;

    private Integer mediaHeight;

    private String aspectRatio;

    private String ratioSource;

    @ToString.Exclude
    private String promptText;

    private String reviewStatus;

    private String reviewReason;

    private String reviewBy;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date reviewTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date publishTime;

    private Integer sortOrder;

    private String status;

    private String delFlag;
}
