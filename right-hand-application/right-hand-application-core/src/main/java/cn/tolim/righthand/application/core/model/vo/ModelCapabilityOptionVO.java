package cn.tolim.righthand.application.core.model.vo;

import cn.tolim.righthand.application.core.billing.vo.ModelBillingDetailVO;
import cn.tolim.righthand.application.core.platform.domain.model.ModelParameter;
import cn.tolim.righthand.application.core.platform.domain.model.ModelParameterRule;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.Data;

@Data
public class ModelCapabilityOptionVO implements Serializable {
    private static final long serialVersionUID = 1L;

    private java.util.Map<String, Object> audio;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @com.alibaba.fastjson2.annotation.JSONField(serialize = false, deserialize = false)
    private Boolean runtimeMusicSupported;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @com.alibaba.fastjson2.annotation.JSONField(serialize = false, deserialize = false)
    private java.util.Map<String, Object> runtimeMusicInputSupport;

    private String code;
    private String label;
    private String generateMode;
    private List<ModelParameter> parameterSchema = new ArrayList<>();
    private List<ModelParameterRule> parameterRules = new ArrayList<>();
    private Map<String, Object> presentation;
    private ModelBillingDetailVO billing;
}
