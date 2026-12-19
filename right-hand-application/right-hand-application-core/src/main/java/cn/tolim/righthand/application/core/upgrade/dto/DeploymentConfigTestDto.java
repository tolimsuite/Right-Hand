package cn.tolim.righthand.application.core.upgrade.dto;

import java.util.List;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class DeploymentConfigTestDto extends DeploymentConfigSaveDto {

    private List<String> targets;
}
