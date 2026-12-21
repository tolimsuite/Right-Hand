package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.billing.dto.BillingCalcResult;
import cn.tolim.righthand.application.core.billing.dto.BillingInput;
import cn.tolim.righthand.application.core.billing.dto.BillingRulePreviewRequest;
import cn.tolim.righthand.application.core.billing.service.BillingAmountCalculator;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/billing")
@RequiredArgsConstructor
public class BillingController extends BaseController {

    private final BillingAmountCalculator billingAmountCalculator;
    private final cn.tolim.righthand.application.core.billing.service.TextFailureRefundService textFailureRefundService;

    public record TextFailureRefundRequest(
            @jakarta.validation.constraints.NotBlank String traceId,

            @jakarta.validation.constraints.NotNull @jakarta.validation.constraints.DecimalMin("0.0001")
            java.math.BigDecimal expectedAmount,

            @jakarta.validation.constraints.NotNull @jakarta.validation.constraints.AssertTrue
            Boolean confirmed) {}

    @PreAuthorize("@ss.hasRole('admin')")
    @org.springframework.web.bind.annotation.GetMapping("/text-failure-refund/{taskId}")
    public AjaxResult textFailureRefundPreview(@org.springframework.web.bind.annotation.PathVariable Long taskId) {
        return success(textFailureRefundService.preview(taskId));
    }

    @cn.tolim.righthand.communal.annotation.Log(
            title = "文本失败原流水退回",
            businessType = cn.tolim.righthand.support.enums.BusinessType.UPDATE)
    @PreAuthorize("@ss.hasRole('admin')")
    @PostMapping("/text-failure-refund/{taskId}")
    public AjaxResult textFailureRefund(
            @org.springframework.web.bind.annotation.PathVariable Long taskId,
            @jakarta.validation.Valid @RequestBody TextFailureRefundRequest request) {
        return success(
                textFailureRefundService.refund(taskId, request.traceId(), request.expectedAmount(), getUsername()));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:edit')")
    @PostMapping("/preview")
    public AjaxResult billingPreview(@RequestBody BillingRulePreviewRequest request) {
        if (request == null) {
            return AjaxResult.error(Messages.get("message.mgt.platform.controller.billing_controller.1"));
        }
        int ruleLen = request.getBillingRuleJson() == null
                ? 0
                : request.getBillingRuleJson().length();
        if (ruleLen > MAX_BILLING_RULE_CHARS) {
            return AjaxResult.error(Messages.get("message.mgt.platform.controller.billing_controller.2"));
        }
        int paramsLen = request.getTestParams() == null
                ? 0
                : request.getTestParams().toString().length();
        if (paramsLen > MAX_BILLING_TEST_PARAMS_CHARS) {
            return AjaxResult.error(Messages.get("message.mgt.platform.controller.billing_controller.3"));
        }
        AiModelConfigVo tempConfig = new AiModelConfigVo();
        tempConfig.setBillingMode("SKU");
        tempConfig.setBillingRuleJson(request.getBillingRuleJson());
        tempConfig.setBillingMultiplier(request.getBillingMultiplier());
        BillingInput input = new BillingInput(null, request.getTestParams());
        BillingCalcResult result = billingAmountCalculator.calculatePreHoldAmount(tempConfig, input);
        return success(result);
    }

    private static final int MAX_BILLING_RULE_CHARS = 64 * 1024;
    private static final int MAX_BILLING_TEST_PARAMS_CHARS = 16 * 1024;
}
