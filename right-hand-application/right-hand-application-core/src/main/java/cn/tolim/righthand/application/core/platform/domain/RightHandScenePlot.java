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
@TableName(value = "right_hand_scene_plot")
public class RightHandScenePlot extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "场景ID")
    @TableField(value = "scene_id")
    private Long sceneId;

    @Excel(name = "项目ID")
    private Long projectId;

    @Excel(name = "剧集ID")
    private Long episodeId;

    @Excel(name = "用户ID")
    private Long userId;

    @Excel(name = "场次序号")
    private String sceneCode;

    @Excel(name = "剧情原文")
    private String plotContent;

    @Excel(name = "剧情梗概")
    private String plotSummary;

    @Excel(name = "出场人物")
    private String characters;

    @Excel(name = "人物动作事件")
    private String characterActions;

    @Excel(name = "角色状态")
    private String characterStates;

    @Excel(name = "关键台词")
    private String keyDialogues;

    @Excel(name = "场次功能")
    private String sceneFunction;

    @Excel(name = "时间坐标")
    private String timeOfDay;

    @Excel(name = "年代坐标")
    private String eraCoordinate;

    @Excel(name = "日期坐标")
    private String dateCoordinate;

    @Excel(name = "气候天象")
    private String weather;

    @Excel(name = "创建来源")
    private String createSource;

    private String delFlag;
}
