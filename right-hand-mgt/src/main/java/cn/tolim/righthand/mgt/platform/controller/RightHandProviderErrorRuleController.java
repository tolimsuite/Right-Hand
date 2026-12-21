package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.common.error.ErrorNormalizer;
import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorResult;
import cn.tolim.righthand.application.core.common.error.rule.ErrorRuleService;
import cn.tolim.righthand.application.core.platform.domain.RightHandProviderErrorRule;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.page.TableDataInfo;
import cn.tolim.righthand.support.result.AjaxResult;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/errorrule")
@RequiredArgsConstructor
public class RightHandProviderErrorRuleController extends BaseController {

    private static final int MAX_TEST_RAW_CHARS = 64 * 1024;

    private final ErrorRuleService errorRuleService;

    @PreAuthorize("@ss.hasPermi('right-hand:errorrule:list')")
    @GetMapping("/list")
    public TableDataInfo list(
            @RequestParam(required = false) String providerCode,
            @RequestParam(required = false) String modelCode,
            @RequestParam(required = false) String errorCode,
            @RequestParam(required = false) Integer enabled) {
        startPage();
        List<RightHandProviderErrorRule> list = errorRuleService.list(providerCode, modelCode, errorCode, enabled);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:errorrule:query')")
    @GetMapping("/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(errorRuleService.get(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:errorrule:add')")
    @Log(title = "错误规则", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody RightHandProviderErrorRule rule) {
        errorRuleService.add(rule, getUsername());
        return success();
    }

    @PreAuthorize("@ss.hasPermi('right-hand:errorrule:edit')")
    @Log(title = "错误规则", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody RightHandProviderErrorRule rule) {
        errorRuleService.update(rule, getUsername());
        return success();
    }

    @PreAuthorize("@ss.hasPermi('right-hand:errorrule:remove')")
    @Log(title = "错误规则", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable("ids") Long[] ids) {
        errorRuleService.delete(Arrays.asList(ids));
        return success();
    }

    @PreAuthorize("@ss.hasPermi('right-hand:errorrule:edit')")
    @Log(title = "错误规则启停", businessType = BusinessType.UPDATE)
    @PostMapping("/toggle")
    public AjaxResult toggle(@RequestBody ToggleRequest req) {
        errorRuleService.toggle(req.getId(), req.getEnabled(), getUsername());
        return success();
    }

    @PreAuthorize("@ss.hasPermi('right-hand:errorrule:test')")
    @PostMapping("/test")
    public AjaxResult test(@RequestBody TestRequest req) {
        String raw = req.getRawMessage();
        if (raw != null && raw.length() > MAX_TEST_RAW_CHARS) {
            log.warn(Messages.get(
                    "log.mgt.platform.controller.right_hand_provider_error_rule_controller.1", raw.length()));
            raw = raw.substring(0, MAX_TEST_RAW_CHARS);
        }
        TaskErrorResult result = ErrorNormalizer.dryRun(
                req.getProviderCode(), req.getModelCode(), req.getHttpStatus() == null ? -1 : req.getHttpStatus(), raw);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("errorCode", result.getErrorCode());
        data.put("errorType", result.getErrorType());
        data.put("errorSource", result.getErrorSource());
        data.put("userMessage", result.getUserMessage());
        data.put("retryable", result.isRetryable());
        return success(data);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:errorrule:refresh')")
    @Log(title = "错误规则缓存重建", businessType = BusinessType.UPDATE)
    @PostMapping("/cache/rebuild")
    public AjaxResult rebuildCache() {
        errorRuleService.rebuildCache();
        return success();
    }

    @PreAuthorize("@ss.hasAnyPermi('right-hand:errorrule:query,right-hand:errorlog:convert')")
    @GetMapping("/error-codes")
    public AjaxResult listErrorCodes() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (TaskErrorCode code : TaskErrorCode.values()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("code", code.name());
            item.put("errorType", code.getErrorType());
            item.put("errorSource", code.getErrorSource());
            item.put("userMessage", code.getUserMessage());
            item.put("retryable", code.isRetryable());
            list.add(item);
        }
        return success(list);
    }

    @lombok.Data
    public static class ToggleRequest {
        private Long id;
        private Integer enabled;
    }

    @lombok.Data
    public static class TestRequest {
        private String providerCode;
        private String modelCode;
        private Integer httpStatus;
        private String rawMessage;
    }
}
