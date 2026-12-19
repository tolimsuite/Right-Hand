package cn.tolim.righthand.application.core.billing.service;

import cn.tolim.righthand.application.core.billing.dto.BillingBudgetViews.AudioQuoteView;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetViews.ImageQuoteView;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetViews.TextQuoteView;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetViews.VideoQuoteView;
import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;

public interface AssistantMediaBillingQuoteService {

    TextQuoteView quoteText(MediaTextGenerateRequest request);

    ImageQuoteView quoteImage(MediaImageGenerateRequest request);

    VideoQuoteView quoteVideo(MediaVideoGenerateRequest request);

    AudioQuoteView quoteAudio(MediaAudioGenerateRequest request);

    VideoQuoteView quoteFrozenReadOnlyVideo(MediaVideoGenerateRequest request, String approvedRequestDigest);

    VideoQuoteView quoteFrozenReadOnlyVideo(
            MediaVideoGenerateRequest request,
            String approvedRequestDigest,
            java.util.Map<String, cn.tolim.righthand.application.core.media.dto.AuthorizedImageAssetSnapshot>
                    authorizedImages);
}
