package cn.tolim.righthand.domain.media;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class VoiceProfileTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-11T00:00:00Z");

    @Test
    void keepsTheMetadataWithASampleAsset() {
        Id voiceProfileId = Id.generate();
        Id sampleAssetId = Id.generate();

        VoiceProfile profile = new VoiceProfile(voiceProfileId, "Narrator", "openai", "tts-1", sampleAssetId,
                VoiceProfileStatus.READY, CREATED_AT);

        assertEquals(voiceProfileId, profile.voiceProfileId());
        assertEquals("Narrator", profile.name());
        assertEquals("openai", profile.provider());
        assertEquals("tts-1", profile.model());
        assertEquals(sampleAssetId, profile.sampleAssetId());
        assertEquals(VoiceProfileStatus.READY, profile.status());
        assertEquals(CREATED_AT, profile.createdAt());
    }

    @Test
    void acceptsAnAbsentSampleAsset() {
        VoiceProfile profile = new VoiceProfile(Id.generate(), "Narrator", "openai", "tts-1", null,
                VoiceProfileStatus.PENDING, CREATED_AT);

        assertNull(profile.sampleAssetId());
    }

    @Test
    void rejectsMissingMandatoryFields() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new VoiceProfile(null, "Narrator", "openai", "tts-1", null, VoiceProfileStatus.READY,
                        CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new VoiceProfile(Id.generate(), " ", "openai", "tts-1", null, VoiceProfileStatus.READY,
                        CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new VoiceProfile(Id.generate(), "Narrator", null, "tts-1", null, VoiceProfileStatus.READY,
                        CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new VoiceProfile(Id.generate(), "Narrator", "openai", null, null, VoiceProfileStatus.READY,
                        CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new VoiceProfile(Id.generate(), "Narrator", "openai", "tts-1", null, null,
                        CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new VoiceProfile(Id.generate(), "Narrator", "openai", "tts-1", null, VoiceProfileStatus.READY,
                        null)).errorCode());
    }

    @Test
    void rejectsOverlongText() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new VoiceProfile(Id.generate(), "n".repeat(121), "openai", "tts-1", null,
                        VoiceProfileStatus.READY, CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new VoiceProfile(Id.generate(), "Narrator", "p".repeat(65), "tts-1", null,
                        VoiceProfileStatus.READY, CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new VoiceProfile(Id.generate(), "Narrator", "openai", "m".repeat(121), null,
                        VoiceProfileStatus.READY, CREATED_AT)).errorCode());
    }
}
