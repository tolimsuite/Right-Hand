package cn.tolim.righthand.application.core.platform.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Style category options")
public class StyleCategoryVO implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "Stable category code", example = "three_d")
    private String code;

    @Schema(description = "Category name in Chinese", example = "3D")
    private String label;
}
