package cn.tolim.righthand.application.core.platform.domain.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class OssUploadResponse {
    @MediaUrl
    private String url;

    private String fileName;

    private String originalFileName;

    private Long fileSize;
}
