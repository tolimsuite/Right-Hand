package cn.tolim.righthand.application.core.compose.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.springframework.web.multipart.MultipartFile;

@Data
public class TencentAsrTestRequest {

    @NotNull(message = "{validation.application_core.compose.dto.tencent_asr_test_request.1}")
    private MultipartFile file;
}
