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
@TableName(value = "right_hand_audio_asset")
public class RightHandAudioAsset extends BaseEntity implements Serializable {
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

    @Excel(name = "配音记录ID")
    private Long audioRecordId;

    @Excel(name = "媒体任务ID")
    private Long mediaTaskId;

    @Excel(name = "音频URL")
    @MediaUrl
    private String audioUrl;

    private Integer durationMs;

    @MediaUrl
    private String avatarUrl;

    @Excel(name = "文件大小")
    private Long fileSize;

    @Excel(name = "音频格式")
    private String audioFormat;

    @Excel(name = "采样率")
    private Integer sampleRate;

    @Excel(name = "配音文字")
    private String ttsText;

    @Excel(name = "音色库ID")
    private Long voiceLibraryId;

    @Excel(name = "模型ID")
    private Long voiceModelId;

    @Excel(name = "音色编码")
    private String voiceCode;

    @Excel(name = "音色名称")
    private String voiceName;

    @Excel(name = "情感")
    private String emotion;

    @Excel(name = "语速")
    private Integer speechRate;

    @Excel(name = "音量")
    private Integer loudnessRate;

    @Excel(name = "音调")
    private Integer pitch;

    @Excel(name = "来源")
    private Integer audioSource;

    @Excel(name = "标题")
    private String assetTitle;

    private String delFlag;
}
