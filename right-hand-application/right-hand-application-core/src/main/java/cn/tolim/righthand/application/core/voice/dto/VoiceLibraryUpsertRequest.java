package cn.tolim.righthand.application.core.voice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import lombok.Data;

@Data
public class VoiceLibraryUpsertRequest {
    private Long id;

    @NotNull(message = "模型不能为空")
    private Long modelId;

    @NotBlank(message = "编码不能为空")
    @Size(max = 128, message = "编码过长")
    private String voiceCode;

    @NotBlank(message = "名称不能为空")
    @Size(max = 100, message = "名称过长")
    private String voiceName;

    @Size(max = 500, message = "头像过长")
    private String avatarUrl;

    @Size(max = 500, message = "试听过长")
    private String sampleUrl;

    @Size(max = 500, message = "文案过长")
    private String sampleText;

    @NotBlank(message = "语言不能为空")
    private String language;

    @NotBlank(message = "性别不能为空")
    private String gender;

    @NotBlank(message = "年龄不能为空")
    private String ageRange;

    private List<String> characterTypes;

    private List<String> voiceStyles;

    private List<String> toneTags;

    private List<String> emotionTags;

    private Boolean supportsEmotion;

    private Boolean supportsSpeed;

    private Boolean supportsPitch;

    private BigDecimal defaultSpeed;

    private BigDecimal defaultPitch;

    private Integer sampleRate;

    private String audioFormat;

    private String offlineTime;

    private Integer sortOrder;

    private String status;

    @Size(max = 500, message = "备注过长")
    private String remark;
}
