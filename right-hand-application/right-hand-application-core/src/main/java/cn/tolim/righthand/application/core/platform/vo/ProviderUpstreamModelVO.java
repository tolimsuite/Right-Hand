package cn.tolim.righthand.application.core.platform.vo;

import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** One model identifier returned by a provider's read-only model list endpoint. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProviderUpstreamModelVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;

    private String ownedBy;
}
