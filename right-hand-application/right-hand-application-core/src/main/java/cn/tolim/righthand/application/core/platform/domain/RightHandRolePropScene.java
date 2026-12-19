package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.annotation.Excel;
import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@TableName(value = "right_hand_role_prop_scene")
public class RightHandRolePropScene extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "项目ID")
    private Long projectId;

    @Excel(name = "剧集ID")
    private Long episodeId;

    @Excel(name = "用户ID")
    private Long userId;

    @Excel(name = "名称(场景/角色/道具)")
    private String name;

    @JsonIgnore
    @TableField(value = "name_normalized")
    private String nameNormalized;

    @Excel(name = "别名")
    private String aliasesName;

    @Excel(name = "角色介绍")
    private String introduction;

    @Excel(name = "性别")
    private String gender;

    @Excel(name = "年龄段")
    private String ageRange;

    @Excel(name = "角色重要性层级")
    private String roleLevel;

    @Excel(name = "角色档案JSON")
    private String profileData;

    @Excel(name = "子形象列表JSON")
    private String expectedAppearances;

    @Excel(name = "简要说明")
    private String summary;

    @Excel(name = "场景可落位位置")
    private String availableSlots;

    @Excel(name = "是否有人群")
    private Integer hasCrowd;

    @Excel(name = "人群类型描述")
    private String crowdDescription;

    @Excel(name = "类型: scene场景, character角色, prop道具")
    private String assetType;

    @Excel(name = "创建来源")
    private String createSource;

    @Excel(name = "首个场次序号")
    private String firstSceneCode;

    private String delFlag;

    @JsonIgnore
    private String deleteReason;

    @JsonIgnore
    private java.util.Date deletedAt;

    @JsonIgnore
    private Long deleteTaskId;
}
