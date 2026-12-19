package cn.tolim.righthand.application.core.generation.service;

import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.generation.dto.GenerationRequests;
import cn.tolim.righthand.application.core.generation.vo.GenerationHistoryResponse;
import cn.tolim.righthand.application.core.generation.vo.GenerationResponse;
import cn.tolim.righthand.application.core.generation.vo.GenerationSessionPage;
import cn.tolim.righthand.application.core.generation.vo.GenerationTaskView;

public interface IGenericGenerationFacade {
    GenerationResponse generateText(GenerationRequests.Text request, GenerationInvocationContext context);

    GenerationResponse submitText(GenerationRequests.Text request, GenerationInvocationContext context);

    BillingQuoteVO quoteText(GenerationRequests.Text request, GenerationInvocationContext context);

    void generateTextStream(
            GenerationRequests.Text request, GenerationInvocationContext context, GenerationStreamSink sink);

    GenerationResponse generateImage(GenerationRequests.Image request, GenerationInvocationContext context);

    GenerationResponse submitImage(GenerationRequests.Image request, GenerationInvocationContext context);

    BillingQuoteVO quoteImage(GenerationRequests.Image request, GenerationInvocationContext context);

    GenerationResponse generateVideo(GenerationRequests.Video request, GenerationInvocationContext context);

    GenerationResponse submitVideo(GenerationRequests.Video request, GenerationInvocationContext context);

    BillingQuoteVO quoteVideo(GenerationRequests.Video request, GenerationInvocationContext context);

    GenerationHistoryResponse history(
            Long sessionId, Long beforeSeq, Integer limit, GenerationInvocationContext context);

    GenerationSessionPage sessions(Integer pageNum, Integer pageSize, GenerationInvocationContext context);

    GenerationTaskView task(Long taskId, GenerationInvocationContext context);
}
