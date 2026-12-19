package cn.tolim.righthand.application.core.platform.domain.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class PromptLibDataDTO {

    private List<PromptLibItem> promptLibList;

    private List<EnumItem> enumList;

    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class PromptLibItem {
        private Long id;

        private String promptType;

        private String promptName;

        private String promptContent;

        @MediaUrl
        private String coverUrl;

        private Long sortOrder;

        private String status;
    }

    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class EnumItem {
        private String enumType;

        private String value;

        private String desc;

        private String category;
    }
}
