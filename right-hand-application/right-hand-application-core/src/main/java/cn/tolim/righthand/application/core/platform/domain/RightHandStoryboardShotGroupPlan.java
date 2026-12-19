package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.annotation.Excel;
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
@TableName(value = "right_hand_storyboard_shot_group_plan")
public class RightHandStoryboardShotGroupPlan extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "任务ID")
    private Long taskId;

    @Excel(name = "项目ID")
    private Long projectId;

    @Excel(name = "剧集ID")
    private Long episodeId;

    @Excel(name = "用户ID")
    private Long userId;

    @Excel(name = "场次剧情ID")
    private Long scenePlotId;

    @Excel(name = "场景资产ID")
    private Long sceneId;

    @Excel(name = "来源场次编码")
    private String sourceSceneCode;

    @Excel(name = "镜头组编码")
    private String groupCode;

    @Excel(name = "镜头组序号")
    private Integer groupIndex;

    @Excel(name = "展示编码")
    private String displayCode;

    @Excel(name = "镜头组剧情内容")
    private String plotContent;

    @Excel(name = "镜头组角色JSON")
    private String charactersJson;

    @Excel(name = "镜头组关键台词JSON")
    private String keyDialoguesJson;

    @Excel(name = "拆分原因")
    private String splitReason;

    @Excel(name = "上一组承接摘要")
    private String previousSummary;

    @Excel(name = "下一组承接摘要")
    private String nextSummary;

    @Excel(name = "状态")
    private String status;

    @Excel(name = "分镜ID")
    private Long storyboardId;

    @Excel(name = "失败原因")
    private String errorMsg;

    private String delFlag;
}
