package cn.tolim.righthand.consumer.assistant.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.assistant.dto.AssistantCommandRecoveryRequests;
import cn.tolim.righthand.application.core.assistant.error.AssistantServiceException;
import cn.tolim.righthand.application.core.assistant.service.AssistantCommandRecoveryService;
import cn.tolim.righthand.application.core.assistant.vo.AssistantViews;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping(API_PATH + "/user/assistant/commands")
public class AssistantCommandRecoveryController {
    private final AssistantCommandRecoveryService service;

    @PostMapping("/page")
    public AjaxResult page(@Valid @RequestBody AssistantCommandRecoveryRequests.Page request) {
        return AjaxResult.success(service.page(SecurityUtils.getUserId(), request));
    }

    @PostMapping("/lookup")
    public AjaxResult lookup(@Valid @RequestBody AssistantCommandRecoveryRequests.Lookup request) {
        return AjaxResult.success(service.lookup(SecurityUtils.getUserId(), request));
    }

    @ExceptionHandler(AssistantServiceException.class)
    public ResponseEntity<AjaxResult> failure(AssistantServiceException exception) {
        return ResponseEntity.status(exception.getHttpStatus())
                .body(AjaxResult.error(exception.getHttpStatus(), exception.getMessage())
                        .put("data", new AssistantViews.Error(exception.getErrorCode(), exception.getDetails())));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<AjaxResult> invalidRequest(MethodArgumentNotValidException exception) {
        return failure(new AssistantServiceException(
                422,
                "COMMAND_RECOVERY_REQUEST_INVALID",
                Messages.get("error.application_core.assistant.service.assistant_command_recovery_service.4"),
                null));
    }
}
