package cn.tolim.righthand.domain.media;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;

public record VoiceProfile(Id voiceProfileId, String name, String provider, String model, Id sampleAssetId,
                           VoiceProfileStatus status, Instant createdAt) {

    public static final int MAX_NAME_LENGTH = 120;
    public static final int MAX_PROVIDER_LENGTH = 64;
    public static final int MAX_MODEL_LENGTH = 120;

    public VoiceProfile {
        Validate.notNull(voiceProfileId, "voiceProfileId");
        Validate.notBlank(name, "name");
        Validate.lengthBetween(name, "name", 1, MAX_NAME_LENGTH);
        Validate.notBlank(provider, "provider");
        Validate.lengthBetween(provider, "provider", 1, MAX_PROVIDER_LENGTH);
        Validate.notBlank(model, "model");
        Validate.lengthBetween(model, "model", 1, MAX_MODEL_LENGTH);
        Validate.notNull(status, "status");
        Validate.notNull(createdAt, "createdAt");
    }
}
