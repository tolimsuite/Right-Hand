package cn.tolim.righthand.application.core.canvas.service;

import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.canvas.dto.CanvasRequests;
import cn.tolim.righthand.application.core.media.dto.MediaTaskResponse;
import java.util.Map;

public interface CanvasGenerationService {
    Map<String, Object> prepareAudioAttachment(CanvasRequests.AudioAttachment request, Long userId);

    MediaTaskResponse generateAudio(CanvasRequests.GenerateAudio request, Long userId);

    BillingQuoteVO quoteAudio(CanvasRequests.AudioQuote request, Long userId);

    MediaTaskResponse generateImage(CanvasRequests.GenerateImage request, Long userId);

    MediaTaskResponse generateVideo(CanvasRequests.GenerateVideo request, Long userId);

    BillingQuoteVO quoteVideoTool(CanvasRequests.VideoToolQuote request, Long userId);

    MediaTaskResponse taskDetail(Long workspaceId, Long taskId, Long userId);

    Map<String, Object> activeTasks(Long workspaceId, Long userId);

    Map<String, Object> taskHistory(CanvasRequests.TaskHistory request, Long userId);

    Map<String, Object> selectResult(CanvasRequests.SelectResult request, Long userId);

    Map<String, Object> adoptTextResult(CanvasRequests.AdoptTextResult request, Long userId);

    void prepareAssistantImageReferences(
            Long workspaceId,
            Long userId,
            String callId,
            java.util.List<Long> resourceIds,
            cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest request);

    void prepareAssistantVideoReferences(
            Long workspaceId,
            Long userId,
            String callId,
            java.util.List<Long> resourceIds,
            cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest request);

    void prepareAssistantVideoReferences(
            Long workspaceId,
            Long userId,
            String callId,
            java.util.List<Long> resourceIds,
            java.util.Map<Long, String> roles,
            cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest request);

    MediaTaskResponse submitAssistantMedia(
            cn.tolim.righthand.application.core.canvas.runtime.RuntimeScopeAccess.Scope target,
            cn.tolim.righthand.application.core.runtime.assistant.admission.RuntimeOperationSubmissionClaim claim,
            String mediaType,
            String requestHash,
            java.util.function.Supplier<MediaTaskResponse> submitter);

    void reconcileBoundTasks();
}
