package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.application.core.platform.vo.StyleCategoryVO;
import cn.tolim.righthand.communal.annotation.Excel;
import cn.tolim.righthand.communal.core.domain.BaseEntity;
import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import java.io.Serializable;
import java.util.List;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@TableName(value = "right_hand_comic_asset")
@Schema(description = "官方素材")
public class RightHandComicAsset extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "类型: scene场景, character角色, prop道具")
    private String assetType;

    @Excel(name = "资产名称")
    private String assetName;

    @Excel(name = "性格/特征描述(用于生成约束)")
    private String personalityDesc;

    @Excel(name = "提示词")
    private String promptText;

    @ToString.Exclude
    private String hiddenStylePromptJson;

    @Excel(name = "主图")
    @MediaUrl
    private String imageUrl;

    @Schema(description = "是否推荐；仅风格素材可配置")
    private Boolean isRecommended;

    @Schema(description = "展示排序号，数值越小越靠前", example = "1000")
    private Integer sortOrder;

    @TableField(exist = false)
    @Schema(description = "查询条件：风格分类代码；all或空表示全部")
    private String categoryCode;

    @TableField(exist = false)
    @Schema(description = "后台维护字段：风格分类代码列表")
    private List<String> categoryCodes;

    @TableField(exist = false)
    @Schema(description = "风格分类标签，按分类展示顺序返回")
    private List<StyleCategoryVO> categories;

    private String delFlag;
}
