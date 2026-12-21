package cn.tolim.righthand.communal.config.test;

import jakarta.validation.constraints.NotBlank;
import java.util.Map;
import lombok.Data;

@Data
public class ConfigTestRequest {

    @NotBlank(message = "{validation.communal.config.test.config_test_request.1}")
    private String testKey;

    private Map<String, Object> payload;
}
