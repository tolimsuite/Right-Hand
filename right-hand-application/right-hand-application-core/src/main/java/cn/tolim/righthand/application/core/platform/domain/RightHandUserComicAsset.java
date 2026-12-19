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
@TableName(value = "right_hand_user_comic_asset")
public class RightHandUserComicAsset extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "用户ID")
    private Long userId;

    @Excel(
            name =
                    "资产类型: reference_character人物参考图, reference_scene场景参考图, reference_prop道具参考图, style风格, pose姿势, expression表情, effect特效, file文件, mood情绪, camera摄影参数")
    private String assetType;

    @Excel(name = "资产名称")
    private String assetName;

    @Excel(name = "特征描述/生成约束")
    private String personalityDesc;

    @Excel(name = "提示词内容")
    private String promptText;

    @ToString.Exclude
    private String hiddenStylePromptJson;

    @Excel(name = "主图URL")
    @MediaUrl
    private String imageUrl;

    @Excel(name = "来源类型: USER用户创建, OFFICIAL_COPY官方复制, AI_GENERATED AI生成")
    private String sourceType;

    @Excel(name = "排序值")
    private Long sortOrder;

    @Excel(name = "状态: 0正常 1停用")
    private String status;

    private String delFlag;
}
