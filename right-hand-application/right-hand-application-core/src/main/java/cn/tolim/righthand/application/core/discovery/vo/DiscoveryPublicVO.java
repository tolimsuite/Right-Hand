package cn.tolim.righthand.application.core.discovery.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Date;
import lombok.Data;

@Data
@Schema(description = "Public Discover content")
public class DiscoveryPublicVO {
    private Long id;
    private String name;
    private String description;
    private String mediaType;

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
    private String sourceType;
    private String publisherName;

    @MediaUrl
    private String publisherAvatar;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date publishTime;
}
