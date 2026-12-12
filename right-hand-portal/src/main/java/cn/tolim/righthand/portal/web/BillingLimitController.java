package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.ops.BillingLimitService;
import cn.tolim.righthand.request.dto.BillingLimitsView;
import cn.tolim.righthand.request.web.ApiRoutes;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiRoutes.BILLING)
public class BillingLimitController {

    private final BillingLimitService limitService;

    public BillingLimitController(BillingLimitService limitService) {
        this.limitService = limitService;
    }

    @Operation(summary = "查询计费限额列表")
    @GetMapping("/limits")
    public BillingLimitsView list() {
        return BillingLimitsView.of(limitService.list());
    }
}
