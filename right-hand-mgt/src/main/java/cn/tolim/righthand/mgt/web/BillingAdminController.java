package cn.tolim.righthand.mgt.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.domain.billing.BillingPeriod;
import cn.tolim.righthand.ops.BillingAdministration;
import cn.tolim.righthand.request.dto.BillingAllocationRequest;
import cn.tolim.righthand.request.dto.BillingLimitRequest;
import cn.tolim.righthand.request.dto.BillingLimitsView;
import cn.tolim.righthand.request.dto.MoneyView;
import cn.tolim.righthand.request.web.ApiRoutes;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

@RestController
@RequestMapping(ApiRoutes.BILLING)
public class BillingAdminController {

    private final BillingAdministration billing;

    public BillingAdminController(BillingAdministration billing) {
        this.billing = billing;
    }

    @Operation(summary = "分配预算配额")
    @PostMapping("/allocations")
    public MoneyView allocate(Authentication authentication, @Valid @RequestBody BillingAllocationRequest request) {
        billing.allocate(request.reference(), Money.of(request.amount(), request.currency()),
                request.reason(), actorId(authentication));
        return MoneyView.of(billing.balance());
    }

    @Operation(summary = "更新计费限额")
    @PutMapping("/limits")
    public BillingLimitsView upsertLimit(Authentication authentication,
                                         @Valid @RequestBody BillingLimitRequest request) {
        return BillingLimitsView.of(billing.upsertLimit(BillingPeriod.fromWire(request.period()),
                new BigDecimal(request.amount()), actorId(authentication)));
    }

    @Operation(summary = "释放任务预留额度")
    @PostMapping("/tasks/{taskId}/release")
    public ResponseEntity<Void> release(Authentication authentication, @PathVariable("taskId") String taskId) {
        billing.release(Id.of(taskId), actorId(authentication));
        return ResponseEntity.noContent().build();
    }

    private static String actorId(Authentication authentication) {
        if (authentication.getPrincipal() instanceof OidcUser oidcUser) {
            return oidcUser.getSubject();
        }
        return authentication.getName();
    }
}
