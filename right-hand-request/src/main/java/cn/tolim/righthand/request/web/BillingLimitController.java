package cn.tolim.righthand.request.web;

import cn.tolim.righthand.domain.billing.BillingPeriod;
import cn.tolim.righthand.ops.BillingLimitService;
import cn.tolim.righthand.request.dto.BillingLimitRequest;
import cn.tolim.righthand.request.dto.BillingLimitsView;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

@RestController
@RequestMapping(ApiRoutes.BILLING)
public class BillingLimitController {

    private final BillingLimitService limitService;

    public BillingLimitController(BillingLimitService limitService) {
        this.limitService = limitService;
    }

    @GetMapping("/limits")
    public BillingLimitsView list() {
        return BillingLimitsView.of(limitService.list());
    }

    @PutMapping("/limits")
    public BillingLimitsView upsert(@Valid @RequestBody BillingLimitRequest request) {
        return BillingLimitsView.of(limitService.upsert(BillingPeriod.fromWire(request.period()),
                new BigDecimal(request.amount())));
    }
}
