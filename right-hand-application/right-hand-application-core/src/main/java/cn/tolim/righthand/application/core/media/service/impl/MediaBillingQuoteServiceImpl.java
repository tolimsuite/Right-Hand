package cn.tolim.righthand.application.core.media.service.impl;

import cn.tolim.righthand.application.core.billing.dto.BillingCalcResult;
import cn.tolim.righthand.application.core.billing.service.BillingPreHoldCalculationService;
import cn.tolim.righthand.application.core.billing.service.BillingQuoteAssembler;
import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.PreparedMediaBillingInput;
import cn.tolim.righthand.application.core.media.service.MediaBillingQuotePreparer;
import cn.tolim.righthand.application.core.media.service.MediaBillingQuoteService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class MediaBillingQuoteServiceImpl implements MediaBillingQuoteService {
    private final MediaBillingQuotePreparer mediaBillingQuotePreparer;
    private final BillingPreHoldCalculationService billingPreHoldCalculationService;
    private final BillingQuoteAssembler billingQuoteAssembler;

    @Override
    public BillingQuoteVO quoteImage(String quoteType, MediaImageGenerateRequest request, int quantity) {
        PreparedMediaBillingInput prepared = mediaBillingQuotePreparer.prepareImageBilling(request);
        return assemble(quoteType, prepared, quantity, false);
    }

    @Override
    public BillingQuoteVO quoteText(String quoteType, MediaTextGenerateRequest request, int quantity) {
        PreparedMediaBillingInput prepared = mediaBillingQuotePreparer.prepareTextBilling(request);
        return assemble(quoteType, prepared, quantity, false);
    }

    @Override
    public BillingQuoteVO quoteVideo(String quoteType, MediaVideoGenerateRequest request, int quantity) {
        PreparedMediaBillingInput prepared = mediaBillingQuotePreparer.prepareVideoBilling(request);
        return assemble(quoteType, prepared, quantity, false);
    }

    @Override
    public BillingQuoteVO quoteReadOnlyVideo(String quoteType, MediaVideoGenerateRequest request, int quantity) {
        PreparedMediaBillingInput prepared = mediaBillingQuotePreparer.prepareReadOnlyVideoBilling(request);
        return assemble(quoteType, prepared, quantity, false);
    }

    @Override
    public BillingQuoteVO quotePlannedImage(String quoteType, MediaImageGenerateRequest request, int quantity) {
        PreparedMediaBillingInput prepared = mediaBillingQuotePreparer.preparePlannedImageBilling(request);
        return assemble(quoteType, prepared, quantity, true);
    }

    private BillingQuoteVO assemble(
            String quoteType, PreparedMediaBillingInput prepared, int quantity, boolean estimated) {
        BillingCalcResult result =
                billingPreHoldCalculationService.calculate(prepared.modelConfig(), prepared.billingInput());
        if (result == null || !result.isMatched()) {
            throw new ServiceException(
                    result == null
                            ? Messages.get("error.application_core.billing.service.impl.billing_facade_service_impl.4")
                            : result.getErrorMessage());
        }
        BillingQuoteVO quote = billingQuoteAssembler.single(quoteType, prepared.modelConfig(), result, quantity);
        return estimated ? billingQuoteAssembler.asEstimated(quote) : quote;
    }
}
