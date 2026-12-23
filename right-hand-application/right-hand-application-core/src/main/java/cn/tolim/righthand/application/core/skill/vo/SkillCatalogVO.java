package cn.tolim.righthand.application.core.skill.vo;

import cn.tolim.righthand.application.core.billing.vo.ModelBillingDetailVO;
import cn.tolim.righthand.application.core.model.vo.CapabilityVO;
import java.util.List;
import lombok.Data;

public final class SkillCatalogVO {
    private SkillCatalogVO() {}

    @Data
    public static class Item {
        private Long id;
        private String skillCode;
        private String name;
        private String description;
        private String capabilityDescription;
        private String iconUrl;
        private String capability;
        private String outputKind;
        private String defaultModelCode;
        private List<ModelItem> models;
    }

    @Data
    public static class ModelItem {
        private String modelCode;
        private String modelName;
        private String description;

        @cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl
        private String modelLogo;

        private String providerName;

        @cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl
        private String providerLogo;

        private Boolean defaultModel;
        private CapabilityVO capability;
        private ModelBillingDetailVO billing;
    }
}
