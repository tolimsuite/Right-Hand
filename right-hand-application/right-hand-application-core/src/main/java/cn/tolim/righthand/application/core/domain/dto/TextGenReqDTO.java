package cn.tolim.righthand.application.core.domain.dto;

import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import java.io.Serial;
import java.io.Serializable;
import lombok.Data;

@Data
public class TextGenReqDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private Long storyboardId;

    private Long userId;

    private String prompt;

    private java.util.List<MediaTextGenerateRequest.TextMessageItem> messages;

    private String modelName;
}
