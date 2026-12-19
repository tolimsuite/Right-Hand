package cn.tolim.righthand.application.core.compose.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.springframework.web.multipart.MultipartFile;

@Data
public class TencentAsrTestRequest {

    @NotNull(message = "请选择测试视频")
    private MultipartFile file;
}
