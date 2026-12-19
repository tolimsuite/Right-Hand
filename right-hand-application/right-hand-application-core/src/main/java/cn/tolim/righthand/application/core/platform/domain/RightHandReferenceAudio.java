package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.annotation.Excel;
import cn.tolim.righthand.communal.core.domain.BaseEntity;
import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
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
@TableName(value = "right_hand_reference_audio")
public class RightHandReferenceAudio extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "用户ID")
    private Long userId;

    @Excel(name = "项目ID")
    private Long projectId;

    @Excel(name = "剧集ID")
    private Long episodeId;

    @Excel(name = "音频名称")
    private String audioName;

    @MediaUrl
    @Excel(name = "音频地址")
    private String audioUrl;

    @Excel(name = "时长毫秒")
    private Integer durationMs;

    @Excel(name = "音频格式")
    private String audioFormat;

    @Excel(name = "文件大小")
    private Long fileSize;

    @Excel(name = "状态")
    private String status;

    private String delFlag;
}
