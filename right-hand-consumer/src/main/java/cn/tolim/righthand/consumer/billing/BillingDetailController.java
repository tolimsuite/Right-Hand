package cn.tolim.righthand.consumer.billing;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.billing.dto.BillingDetailRequest;
import cn.tolim.righthand.application.core.billing.service.IBillingDetailQueryService;
import cn.tolim.righthand.communal.annotation.Anonymous;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/public/billing")
public class BillingDetailController extends BaseController {
    @Resource
    private IBillingDetailQueryService billingDetailQueryService;

    @Anonymous
    @PostMapping("/detail")
    public AjaxResult detail(@RequestBody BillingDetailRequest request) {
        return success(billingDetailQueryService.queryBillingDetail(request));
    }
}
