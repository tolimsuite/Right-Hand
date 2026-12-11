package cn.tolim.righthand.request.api;

import cn.tolim.righthand.domain.media.VoiceProfile;

public record VoiceProfileView(String voiceProfileId, String name, String provider, String model,
                               String sampleAssetId, String status, String createdAt) {

    public static VoiceProfileView of(VoiceProfile profile) {
        return new VoiceProfileView(profile.voiceProfileId().value(), profile.name(), profile.provider(),
                profile.model(), profile.sampleAssetId() == null ? null : profile.sampleAssetId().value(),
                profile.status().wireValue(), profile.createdAt().toString());
    }
}
