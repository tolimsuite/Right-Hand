package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.domain.media.VoiceProfile;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record VoiceProfileCreateRequest(@NotBlank @Size(max = VoiceProfile.MAX_NAME_LENGTH) String name,
                                        @NotBlank @Size(max = VoiceProfile.MAX_PROVIDER_LENGTH) String provider,
                                        @NotBlank @Size(max = VoiceProfile.MAX_MODEL_LENGTH) String model,
                                        @Size(max = VoiceProfile.MAX_VOICE_ID_LENGTH) String voiceId,
                                        String sampleAssetId,
                                        String status) {
}
