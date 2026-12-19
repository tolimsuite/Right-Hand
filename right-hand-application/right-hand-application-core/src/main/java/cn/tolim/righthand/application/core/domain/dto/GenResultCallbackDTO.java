package cn.tolim.righthand.application.core.domain.dto;

import java.io.Serial;
import java.io.Serializable;
import lombok.Data;

@Data
public class GenResultCallbackDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private Long recordId;

    private Long userId;

    private String target;

    private String assetType;

    private String fileUrl;

    private String mediaType;
}
