package cn.tolim.righthand.application.core.upgrade.dto;

import java.util.List;
import lombok.Data;

@Data
public class OfficialGatewaySaveDto {

    private Boolean enabled;

    private String baseUrl;

    private String apiKey;

    private List<Long> excludedModelIds;

    private List<Long> excludedProviderIds;
}
