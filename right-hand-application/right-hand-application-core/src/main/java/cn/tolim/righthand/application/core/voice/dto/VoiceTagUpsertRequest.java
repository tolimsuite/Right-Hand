package cn.tolim.righthand.application.core.voice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class VoiceTagUpsertRequest {
    private Long id;

    @NotBlank(message = "{validation.application_core.prompt.dto.enum_dict_list_request.1}")
    private String tagType;

    @NotBlank(message = "{validation.application_core.voice.dto.voice_library_upsert_request.1}")
    @Size(max = 64, message = "{validation.application_core.voice.dto.voice_library_upsert_request.2}")
    private String tagCode;

    @NotBlank(message = "{validation.application_core.discovery.dto.admin_discovery_save_request.2}")
    @Size(max = 128, message = "{validation.application_core.asset.audio.dto.reference_audio_rename_request.2}")
    private String tagName;

    private Integer sortOrder;

    private String status;

    @Size(max = 500, message = "{validation.application_core.voice.dto.voice_library_upsert_request.9}")
    private String remark;
}
