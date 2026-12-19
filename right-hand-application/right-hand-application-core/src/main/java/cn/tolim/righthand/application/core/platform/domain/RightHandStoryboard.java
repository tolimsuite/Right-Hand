package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.annotation.Excel;
import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@TableName(value = "right_hand_storyboard")
public class RightHandStoryboard extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "项目ID")
    private Long projectId;

    @Excel(name = "剧集ID")
    private Long episodeId;

    @Excel(name = "来源场景ID")
    @TableField(value = "source_scene_id")
    private Long sourceSceneId;

    @Excel(name = "所属用户ID")
    private Long userId;

    @Excel(name = "分镜序号")
    private Long sortOrder;

    @Excel(name = "分镜标题")
    private String title;

    private String storyScript;

    private String dialogueText;

    @Excel(name = "所属批次ID")
    @TableField(value = "batch_id")
    private Long batchId;

    @Excel(name = "来源场次序号")
    @TableField(value = "source_scene_code")
    private String sourceSceneCode;

    @Excel(name = "选中的最终分镜图ID")
    private Long finalImageId;

    @Excel(name = "选定的最终视频ID")
    private Long finalVideoId;

    @Excel(name = "选定的最终配音ID")
    private Long finalAudioId;

    private String delFlag;

    @TableField(value = "script_params")
    private String scriptParams;

    @TableField(value = "image_prompt")
    private String imagePrompt;

    private String scriptImageReferences;

    private String imagePromptReferences;

    @TableField(value = "image_prompt_raw")
    private String imagePromptRaw;

    @TableField(value = "grid_type")
    private String gridType;

    @TableField(value = "video_prompt")
    private String videoPrompt;

    @TableField(value = "video_prompt_image")
    private String videoPromptImage;
}
