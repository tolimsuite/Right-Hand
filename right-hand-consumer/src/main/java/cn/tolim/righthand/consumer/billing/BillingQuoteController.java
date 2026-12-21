package cn.tolim.righthand.consumer.billing;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.billing.dto.BillingQuoteRequest;
import cn.tolim.righthand.application.core.billing.service.BillingQuoteService;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/user/billing")
@RequiredArgsConstructor
public class BillingQuoteController extends BaseController {
    private final BillingQuoteService billingQuoteService;

    @PostMapping("/quote")
    public AjaxResult quote(@Valid @RequestBody BillingQuoteRequest request) {
        return success(billingQuoteService.quote(request, SecurityUtils.getUserId()));
    }
}
