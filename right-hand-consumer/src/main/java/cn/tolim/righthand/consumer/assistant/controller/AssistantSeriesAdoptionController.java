package cn.tolim.righthand.consumer.assistant.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.assistant.creative.series.CreativeSeriesAdoptionService;
import cn.tolim.righthand.application.core.assistant.creative.series.dto.SeriesAdoptionRequests;
import cn.tolim.righthand.application.core.assistant.error.AssistantServiceException;
import cn.tolim.righthand.application.core.assistant.vo.AssistantViews;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/user/assistant/artifact/adoption/series")
public class AssistantSeriesAdoptionController {
    @Resource
    private CreativeSeriesAdoptionService seriesAdoption;

    @PostMapping("/capabilities")
    public AjaxResult capabilities(@Valid @RequestBody SeriesAdoptionRequests.Capabilities request) {
        return AjaxResult.success(seriesAdoption.capabilities(SecurityUtils.getUserId(), request));
    }

    @PostMapping
    public AjaxResult commit(@Valid @RequestBody SeriesAdoptionRequests.Commit request) {
        return AjaxResult.success(seriesAdoption.commit(SecurityUtils.getUserId(), request));
    }

    @ExceptionHandler(AssistantServiceException.class)
    public ResponseEntity<AjaxResult> handleAssistantFailure(AssistantServiceException exception) {
        log.info("assistant series adoption rejected, code={}", exception.getErrorCode());
        AssistantViews.Error error = new AssistantViews.Error(exception.getErrorCode(), exception.getDetails());
        return ResponseEntity.status(exception.getHttpStatus())
                .body(AjaxResult.error(exception.getHttpStatus(), exception.getMessage())
                        .put("data", error));
    }
}
