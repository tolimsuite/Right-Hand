package cn.tolim.righthand.application.core.storyboard.vo;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class StoryboardRefImageVO {

    private Integer n;

    private String name;

    private String assetKind;

    private String assetName;

    private String url;

    private String type;
}
