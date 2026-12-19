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
@TableName(value = "right_hand_audio_record")
public class RightHandAudioRecord extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "用户ID")
    private Long userId;

    @Excel(name = "项目ID")
    private Long projectId;

    @Excel(name = "剧集ID")
    private Long episodeId;

    @Excel(name = "分镜ID")
    private Long storyboardId;

    @Excel(name = "音频来源")
    private Integer audioSource;

    @Excel(name = "配音文本")
    private String ttsText;

    @Excel(name = "配音模型ID")
    private Long voiceModelId;

    @Excel(name = "音色库ID")
    private Long voiceLibraryId;

    @Excel(name = "音色编码")
    private String timbreCode;

    @Excel(name = "配音文件")
    @MediaUrl
    private String audioUrl;

    @Excel(name = "音频时长(ms)")
    private Integer durationMs;

    @Excel(name = "是否对口型")
    private Integer enableLipSync;

    @Excel(name = "对口型视频")
    @MediaUrl
    private String syncVideoUrl;

    @Excel(name = "TTS任务ID")
    private Long ttsMediaTaskId;

    @Excel(name = "对口型任务ID")
    private Long syncMediaTaskId;

    @Excel(name = "业务状态")
    private String status;

    @Excel(name = "失败原因")
    private String errorMessage;

    private String delFlag;

    private String composeBatchId;
}
