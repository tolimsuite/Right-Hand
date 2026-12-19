package cn.tolim.righthand.application.core.media.service;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.PreparedMediaBillingInput;

public interface MediaBillingQuotePreparer {
    PreparedMediaBillingInput prepareImageBilling(MediaImageGenerateRequest request);

    PreparedMediaBillingInput prepareImageBilling(MediaImageGenerateRequest request, AiModelConfigVo testedModel);

    PreparedMediaBillingInput prepareTrustedImageBilling(MediaImageGenerateRequest request);

    PreparedMediaBillingInput preparePlannedImageBilling(MediaImageGenerateRequest request);

    PreparedMediaBillingInput prepareVideoBilling(MediaVideoGenerateRequest request);

    PreparedMediaBillingInput prepareReadOnlyVideoBilling(MediaVideoGenerateRequest request);

    PreparedMediaBillingInput prepareReadOnlyVideoBilling(
            MediaVideoGenerateRequest request, AiModelConfigVo testedModel);

    PreparedMediaBillingInput prepareTrustedVideoBilling(MediaVideoGenerateRequest request);

    PreparedMediaBillingInput preparePlannedVideoBilling(MediaVideoGenerateRequest request);

    PreparedMediaBillingInput prepareTextBilling(MediaTextGenerateRequest request);

    PreparedMediaBillingInput prepareTrustedTextBilling(MediaTextGenerateRequest request);

    PreparedMediaBillingInput prepareAudioBilling(MediaAudioGenerateRequest request);

    PreparedMediaBillingInput prepareTrustedAudioBilling(MediaAudioGenerateRequest request);
}
