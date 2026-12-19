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
@TableName(value = "right_hand_role_prop_scene_form")
public class RightHandRolePropSceneForm extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "关联的主表ID (对应right_hand_role_prop_scene表的id)")
    private Long assetId;

    @Excel(name = "项目ID")
    private Long projectId;

    @Excel(name = "剧集ID")
    private Long episodeId;

    @Excel(name = "用户ID")
    private Long userId;

    @Excel(name = "形态名称 (例如：常服、战损版、侧脸)")
    private String name;

    @Excel(name = "形象变更原因")
    private String changeReason;

    @Excel(name = "AI生成提示词 (该形态的专属特征提示词)")
    private String promptText;

    private String visualDescStatus;

    private String createSource;

    private String delFlag;
}
