package cn.tolim.righthand.application.core.platform.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "风格分类选项")
public class StyleCategoryVO implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "稳定分类代码", example = "three_d")
    private String code;

    @Schema(description = "分类中文名称", example = "3D")
    private String label;
}
