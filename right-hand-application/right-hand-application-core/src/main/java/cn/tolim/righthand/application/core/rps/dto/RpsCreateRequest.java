package cn.tolim.righthand.application.core.rps.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Data;

@Data
public class RpsCreateRequest {

    @NotNull(message = "{validation.application_core.episode.dto.user_episode_create_request.1}")
    private Long projectId;

    @NotNull(message = "{validation.application_core.episode.dto.user_episode_delete_request.1}")
    private Long episodeId;

    @NotBlank(message = "{validation.application_core.rps.dto.rps_create_request.1}")
    @Size(max = 100, message = "{validation.application_core.rps.dto.rps_create_request.2}")
    private String name;

    @NotBlank(message = "{validation.application_core.rps.dto.rps_create_request.3}")
    private String assetType;

    @JsonAlias("aliases")
    private String aliasesName;

    private String introduction;

    private String gender;

    @JsonAlias("age_range")
    private String ageRange;

    @JsonAlias("role_level")
    private String roleLevel;

    @JsonAlias("profile_data")
    private String profileData;

    @JsonAlias("expected_appearances")
    private List<ExpectedAppearanceItem> expectedAppearances;

    private String summary;

    @JsonAlias("available_slots")
    private String availableSlots;

    @JsonAlias("has_crowd")
    private Integer hasCrowd;

    @JsonAlias("crowd_description")
    private String crowdDescription;

    private String archetype;

    @JsonAlias("era_period")
    private String eraPeriod;

    private String occupation;

    @JsonAlias("costume_tier")
    private Integer costumeTier;

    @JsonAlias("social_class")
    private String socialClass;

    @JsonAlias("visual_keywords")
    private List<String> visualKeywords;

    @JsonAlias("personality_tags")
    private List<String> personalityTags;

    @JsonAlias("suggested_colors")
    private List<String> suggestedColors;

    @JsonAlias("primary_identifier")
    private String primaryIdentifier;
}
