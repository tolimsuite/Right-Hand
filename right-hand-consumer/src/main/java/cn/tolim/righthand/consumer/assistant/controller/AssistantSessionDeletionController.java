package cn.tolim.righthand.consumer.assistant.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.assistant.error.AssistantServiceException;
import cn.tolim.righthand.application.core.assistant.service.AssistantSessionDeletionService;
import cn.tolim.righthand.application.core.assistant.vo.AssistantViews;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping(API_PATH + "/user/assistant")
public class AssistantSessionDeletionController {
    private final AssistantSessionDeletionService sessions;

    public record Delete(
            @NotNull @Positive Long sessionId,
            @NotNull @Min(0) Long expectedRevision,
            @NotBlank @Size(max = 128) String clientRequestId) {}

    @PostMapping("/session/delete")
    public AjaxResult delete(@Valid @RequestBody Delete request) throws Exception {
        return AjaxResult.success(sessions.delete(
                SecurityUtils.getUserId(), request.sessionId(), request.expectedRevision(), request.clientRequestId()));
    }

    @ExceptionHandler(AssistantServiceException.class)
    public ResponseEntity<AjaxResult> handleAssistantFailure(AssistantServiceException exception) {
        return ResponseEntity.status(exception.getHttpStatus())
                .body(AjaxResult.error(exception.getHttpStatus(), exception.getMessage())
                        .put("data", new AssistantViews.Error(exception.getErrorCode(), exception.getDetails())));
    }
}
