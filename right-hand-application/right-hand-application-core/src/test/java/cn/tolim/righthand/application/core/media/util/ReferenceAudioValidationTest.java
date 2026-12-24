package cn.tolim.righthand.application.core.media.util;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.ReferenceAudioInput;
import cn.tolim.righthand.support.exception.ServiceException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReferenceAudioValidationTest {
    private static AiModelConfigVo config(boolean required) {
        AiModelConfigVo config = new AiModelConfigVo();
        config.setCapabilityJson("{\"supportsReferenceAudio\":true,\"referenceAudioRequiresGeneratedAudio\":false,"
                + "\"referenceAudioRequired\":" + required + ",\"maxReferenceAudios\":1,"
                + "\"referenceAudioMinDurationSeconds\":2,\"referenceAudioMaxDurationSeconds\":60,"
                + "\"referenceAudioMaxTotalDurationSeconds\":60,\"referenceAudioMaxFileSizeMb\":10,"
                + "\"referenceAudioFormats\":[\"wav\",\"mp3\"]}");
        return config;
    }

    private static ReferenceAudioInput audio(long fileSize, int durationMs) {
        ReferenceAudioInput audio = new ReferenceAudioInput();
        audio.setSampleUrl("https://example.test/reference.wav");
        audio.setFormat("wav");
        audio.setDurationMs(durationMs);
        audio.setFileSize(fileSize);
        return audio;
    }

    @Test
    void requiredReferenceAudioRejectsMissingAudioWithReadableMessage() {
        MediaVideoGenerateRequest request = new MediaVideoGenerateRequest();
        ServiceException error = assertThrows(
                ServiceException.class,
                () -> ModelCapabilityValidator.normalizeAndValidateReferenceAudios(config(true), request));
        assertTrue(error.getMessage().contains("请上传参考音频"));
    }

    @Test
    void optionalReferenceAudioStillAllowsNoAudio() {
        MediaVideoGenerateRequest request = new MediaVideoGenerateRequest();
        assertDoesNotThrow(() -> ModelCapabilityValidator.normalizeAndValidateReferenceAudios(config(false), request));
    }

    @Test
    void referenceAudioOverTenMegabytesIsRejectedBeforeForwarding() {
        MediaVideoGenerateRequest request = new MediaVideoGenerateRequest();
        ReferenceAudioInput tooLarge = audio(10L * 1024L * 1024L + 1L, 4000);
        request.setReferenceAudios(new ArrayList<>(List.of(tooLarge)));
        ServiceException error = assertThrows(
                ServiceException.class,
                () -> ModelCapabilityValidator.normalizeAndValidateReferenceAudios(config(false), request));
        assertTrue(error.getMessage().contains("参考音频文件过大"));
    }

    @Test
    void referenceAudioWithAcceptedMetadataIsKeptAndReindexed() {
        MediaVideoGenerateRequest request = new MediaVideoGenerateRequest();
        ReferenceAudioInput valid = audio(128044L, 4000);
        valid.setIndex(9);
        request.setReferenceAudios(new ArrayList<>(List.of(valid)));
        ModelCapabilityValidator.normalizeAndValidateReferenceAudios(config(true), request);
        assertEquals(1, request.getReferenceAudios().size());
        assertEquals(1, request.getReferenceAudios().get(0).getIndex());
        assertEquals(128044L, request.getReferenceAudios().get(0).getFileSize());
    }
}
