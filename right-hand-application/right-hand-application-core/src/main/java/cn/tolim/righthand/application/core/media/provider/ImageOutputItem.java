package cn.tolim.righthand.application.core.media.provider;

import java.util.Map;
import lombok.Data;

@Data
public class ImageOutputItem {
    private String url;
    private Integer width;
    private Integer height;
    private Integer zIndex;
    private String name;
    private String description;
    private String outputFormat;
    private String background;
    private Map<String, Object> boundingBox;
    private Map<String, Object> textRecognition;
}
