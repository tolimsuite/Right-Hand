package cn.tolim.righthand.application.core.projectgenconfig.matrix.vo;

import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class GenPoolModelOptionVO {
    private String value;

    private String label;

    private List<String> sizeOptions;

    private List<String> aspectRatioOptions;

    private String defaultSize;

    private String defaultAspectRatio;

    private Boolean supportsSizePreset;

    private Boolean supportsAspectRatio;
}
