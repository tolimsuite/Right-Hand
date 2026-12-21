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

    @NotNull(message = "{validation.application_core.billing.dto.image_pricing_quote_payload.1}")
    private Long modelId;

    @NotBlank(message = "{validation.application_core.voice.dto.voice_library_upsert_request.1}")
    @Size(max = 128, message = "{validation.application_core.voice.dto.voice_library_upsert_request.2}")
    private String voiceCode;

    @NotBlank(message = "{validation.application_core.discovery.dto.admin_discovery_save_request.2}")
    @Size(max = 100, message = "{validation.application_core.asset.audio.dto.reference_audio_rename_request.2}")
    private String voiceName;

    @Size(max = 500, message = "{validation.application_core.voice.dto.voice_library_upsert_request.3}")
    private String avatarUrl;

    @Size(max = 500, message = "{validation.application_core.voice.dto.voice_library_upsert_request.4}")
    private String sampleUrl;

    @Size(max = 500, message = "{validation.application_core.voice.dto.voice_library_upsert_request.5}")
    private String sampleText;

    @NotBlank(message = "{validation.application_core.voice.dto.voice_library_upsert_request.6}")
    private String language;

    @NotBlank(message = "{validation.application_core.voice.dto.voice_library_upsert_request.7}")
    private String gender;

    @NotBlank(message = "{validation.application_core.voice.dto.voice_library_upsert_request.8}")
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

    @Size(max = 500, message = "{validation.application_core.voice.dto.voice_library_upsert_request.9}")
    private String remark;
}
