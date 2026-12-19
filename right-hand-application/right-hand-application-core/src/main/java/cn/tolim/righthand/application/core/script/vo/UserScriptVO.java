package cn.tolim.righthand.application.core.script.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.util.Date;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class UserScriptVO {

    private Long id;

    private Long projectId;

    private Long episodeId;

    private String originalText;

    private String contentHash;

    private Integer isExtracted;

    private Integer comicVersion;

    private Integer status;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date updateTime;
}
