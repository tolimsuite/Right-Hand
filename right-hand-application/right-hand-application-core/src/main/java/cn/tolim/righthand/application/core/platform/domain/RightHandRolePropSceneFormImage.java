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
@TableName(value = "right_hand_role_prop_scene_form_image")
public class RightHandRolePropSceneFormImage extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "关联形态ID")
    private Long formId;

    @Excel(name = "主资产ID")
    private Long assetId;

    @Excel(name = "项目ID")
    private Long projectId;

    @Excel(name = "剧集ID")
    private Long episodeId;

    @Excel(name = "用户ID")
    private Long userId;

    @Excel(name = "图片名称")
    private String name;

    @Excel(name = "形态图URL")
    @MediaUrl
    private String imageUrl;

    @Excel(name = "来源类型")
    private String sourceType;

    @Excel(name = "提示词下标")
    private Integer descriptionIndex;

    @ToString.Exclude
    private String promptSnapshot;

    private String referenceImages;

    private String batchNo;

    private Integer sortOrder;

    @Excel(name = "是否使用中")
    private Integer isUse;

    private String imageStatus;

    private String failReason;

    private Integer isSplitSource;

    private Integer isSplitChild;

    private Long splitParentImageId;

    private String delFlag;

    public void setName(String name) {
        this.name = (name == null) ? null : name.trim();
    }
}
