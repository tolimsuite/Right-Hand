package cn.tolim.righthand.consumer.assistant.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.assistant.error.AssistantServiceException;
import cn.tolim.righthand.application.core.assistant.source.dto.SourceImportRequests;
import cn.tolim.righthand.application.core.assistant.source.service.AssistantSourceImportService;
import cn.tolim.righthand.application.core.assistant.vo.AssistantViews;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/user/assistant/source/import")
public class AssistantSourceImportController {
    @Resource
    private AssistantSourceImportService imports;

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public AjaxResult upload(@Valid @ModelAttribute SourceImportRequests.Upload request) {
        return AjaxResult.success(imports.upload(SecurityUtils.getUserId(), request));
    }

    @PostMapping("/page")
    public AjaxResult page(@Valid @RequestBody SourceImportRequests.Page request) {
        return AjaxResult.success(imports.page(SecurityUtils.getUserId(), request));
    }

    @PostMapping("/detail")
    public AjaxResult detail(@Valid @RequestBody SourceImportRequests.Detail request) {
        return AjaxResult.success(imports.detail(SecurityUtils.getUserId(), request));
    }

    @PostMapping("/command")
    public AjaxResult command(@Valid @RequestBody SourceImportRequests.Lookup request) {
        return AjaxResult.success(imports.lookup(SecurityUtils.getUserId(), request));
    }

    @PostMapping("/content")
    public AjaxResult content(@Valid @RequestBody SourceImportRequests.Content request) {
        return AjaxResult.success(imports.content(SecurityUtils.getUserId(), request));
    }

    @PostMapping("/advance")
    public AjaxResult advance(@Valid @RequestBody SourceImportRequests.Advance request) {
        return AjaxResult.success(imports.advance(SecurityUtils.getUserId(), request));
    }

    @PostMapping("/cancel")
    public AjaxResult cancel(@Valid @RequestBody SourceImportRequests.Cancel request) {
        return AjaxResult.success(imports.cancel(SecurityUtils.getUserId(), request));
    }

    @ExceptionHandler(AssistantServiceException.class)
    public ResponseEntity<AjaxResult> failure(AssistantServiceException error) {
        log.info("source import API rejected, code={}", error.getErrorCode());
        return ResponseEntity.status(error.getHttpStatus())
                .body(AjaxResult.error(error.getHttpStatus(), error.getMessage())
                        .put("data", new AssistantViews.Error(error.getErrorCode(), error.getDetails())));
    }
}
