package cn.tolim.righthand.application.core.rps.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Data;

@Data
public class RpsFormCreateRequest {

    @NotNull(message = "项目ID不能为空")
    private Long projectId;

    @NotNull(message = "剧集ID不能为空")
    private Long episodeId;

    @NotNull(message = "主表资产ID不能为空")
    private Long assetId;

    @MediaUrl
    private String imageUrl;

    @Size(max = 100, message = "形态名称不能超过100个字符")
    private String name;

    @Size(max = 200, message = "形象变更原因不能超过200个字符")
    private String changeReason;

    private String sourceType;
    private String promptText;

    @JsonAlias("asset_type")
    private String assetType;

    @JsonAlias("prompt_version")
    private String promptVersion;

    @JsonAlias("appearance_id")
    private Integer appearanceId;

    private String descriptions;
    private String summary;

    private String introduction;

    @JsonAlias("has_crowd")
    private Integer hasCrowd;

    @JsonAlias("crowd_description")
    private String crowdDescription;

    @JsonAlias("available_slots")
    private List<String> availableSlots;
}
