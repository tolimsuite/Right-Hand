package cn.tolim.righthand.application.core.platform.vo;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;

/** Result of reading the upstream model catalog with a provider's saved credentials. */
@Data
public class ProviderUpstreamModelListVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long providerId;

    private String providerName;

    private String providerCode;

    private String endpoint;

    private List<ProviderUpstreamModelVO> models = new ArrayList<>();

    public int getCount() {
        return models == null ? 0 : models.size();
    }
}
