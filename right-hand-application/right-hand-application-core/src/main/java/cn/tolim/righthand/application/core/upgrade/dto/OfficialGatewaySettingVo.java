package cn.tolim.righthand.application.core.upgrade.dto;

import java.util.List;
import lombok.Data;

@Data
public class OfficialGatewaySettingVo {

    private boolean enabled;

    private String baseUrl;

    private String apiKeyMasked;

    private boolean hasApiKey;

    private List<Long> excludedModelIds;

    private List<Long> excludedProviderIds;
}
