package cn.tolim.righthand.application.core.domain.dto;

import java.io.Serial;
import java.io.Serializable;
import lombok.Data;

@Data
public class ImageGenReqDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private Long storyboardId;

    private Long userId;

    private GenerationParams genParams;
}
