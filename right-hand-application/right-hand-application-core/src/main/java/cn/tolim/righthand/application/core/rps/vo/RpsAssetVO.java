package cn.tolim.righthand.application.core.rps.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class RpsAssetVO {

    private Long id;

    private String assetType;

    private String createSource;

    private String assetName;

    private Boolean voiceChanged;

    private String voiceChangedTip;
    private String introduction;

    private String summary;
    private String aliasesName;

    private String gender;

    private String ageRange;

    private String roleLevel;

    private String archetype;

    private String eraPeriod;

    private String occupation;

    private Integer costumeTier;

    private String socialClass;

    private List<String> visualKeywords;

    private List<String> personalityTags;

    private List<String> suggestedColors;

    private String primaryIdentifier;

    private List<Object> expectedAppearances;
    private List<String> availableSlots;

    private Integer hasCrowd;

    private String crowdDescription;
    private List<RpsFormVO> forms;

    private Long imgId;

    private cn.tolim.righthand.application.core.rps.voice.vo.RoleVoiceBindingVO voiceBinding;
}
