package cn.tolim.righthand.application.core.script.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.springframework.web.multipart.MultipartFile;

@Data
public class UserScriptUploadRequest {

    @NotNull(message = "项目ID不能为空")
    private Long projectId;

    private Long episodeId;

    private MultipartFile file;
}
