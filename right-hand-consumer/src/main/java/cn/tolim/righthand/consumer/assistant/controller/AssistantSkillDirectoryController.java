package cn.tolim.righthand.consumer.assistant.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.assistant.error.AssistantServiceException;
import cn.tolim.righthand.application.core.assistant.service.AssistantSkillDirectoryService;
import cn.tolim.righthand.application.core.assistant.vo.AssistantViews;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping(API_PATH + "/user/assistant/skills")
public class AssistantSkillDirectoryController {
    private final AssistantSkillDirectoryService directory;

    @PostMapping("/page")
    public AjaxResult page(@Valid @RequestBody AssistantSkillDirectoryService.Request request) {
        return AjaxResult.success(directory.page(SecurityUtils.getUserId(), request));
    }

    @ExceptionHandler(AssistantServiceException.class)
    public ResponseEntity<AjaxResult> failure(AssistantServiceException error) {
        return ResponseEntity.status(error.getHttpStatus())
                .body(AjaxResult.error(error.getHttpStatus(), error.getMessage())
                        .put("data", new AssistantViews.Error(error.getErrorCode(), error.getDetails())));
    }
}
