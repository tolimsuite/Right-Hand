package cn.tolim.righthand.application.core.upgrade.dto;

import java.util.List;
import java.util.Map;
import lombok.Data;

@Data
public class DeploymentConfigVo {

    private String mode;

    private String configPath;

    private String defaultConfigPath;

    private String allowedConfigRoot;

    private Map<String, String> values;

    private List<String> configuredSecrets;
}
