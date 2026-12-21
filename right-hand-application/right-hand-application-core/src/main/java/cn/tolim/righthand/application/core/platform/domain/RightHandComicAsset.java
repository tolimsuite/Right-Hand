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
@Schema(description = "Official assets")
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

    @Schema(description = "Whether recommended; configurable only for style assets")
    private Boolean isRecommended;

    @Schema(description = "Display order number; lower values come first", example = "1000")
    private Integer sortOrder;

    @TableField(exist = false)
    @Schema(description = "Query filter: style category code; all or empty means all")
    private String categoryCode;

    @TableField(exist = false)
    @Schema(description = "Admin-maintained field: list of style category codes")
    private List<String> categoryCodes;

    @TableField(exist = false)
    @Schema(description = "Style category labels, returned in category display order")
    private List<StyleCategoryVO> categories;

    private String delFlag;
}
