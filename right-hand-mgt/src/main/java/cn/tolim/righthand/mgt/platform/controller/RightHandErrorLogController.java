package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.common.error.rule.ErrorLogRuleConversionService;
import cn.tolim.righthand.application.core.common.error.rule.RightHandErrorLogQueryService;
import cn.tolim.righthand.application.core.platform.domain.RightHandErrorLog;
import cn.tolim.righthand.application.core.platform.domain.RightHandProviderErrorRule;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.page.TableDataInfo;
import cn.tolim.righthand.support.result.AjaxResult;
import java.util.List;
import java.util.Objects;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/errorlog")
@RequiredArgsConstructor
public class RightHandErrorLogController extends BaseController {

    private final RightHandErrorLogQueryService errorLogQueryService;
    private final ErrorLogRuleConversionService ruleConversionService;

    @PreAuthorize("@ss.hasPermi('right-hand:errorlog:list')")
    @GetMapping("/list")
    public TableDataInfo list(
            @RequestParam(required = false) String providerCode,
            @RequestParam(required = false) Boolean onlyUnmatched) {
        startPage();
        List<RightHandErrorLog> list = errorLogQueryService.list(providerCode, onlyUnmatched);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:errorlog:list')")
    @GetMapping("/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(errorLogQueryService.get(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:errorlog:convert')")
    @GetMapping("/{id}/rule-draft")
    public AjaxResult getRuleDraft(@PathVariable("id") Long id) {
        return success(ruleConversionService.buildDraft(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:errorlog:convert')")
    @Log(title = "错误样本转规则", businessType = BusinessType.INSERT)
    @PostMapping("/convert")
    public AjaxResult convert(@RequestBody ConvertRequest request) {
        if (Objects.isNull(request)) {
            log.info(Messages.get("log.mgt.platform.controller.right_hand_error_log_controller.1"));
            throw new ServiceException(Messages.get("error.mgt.platform.controller.right_hand_error_log_controller.1"));
        }
        Long ruleId = ruleConversionService.convert(request.getErrorLogId(), request.getRule(), getUsername());
        return success(ruleId);
    }

    @Data
    public static class ConvertRequest {
        private Long errorLogId;

        private RightHandProviderErrorRule rule;
    }
}
