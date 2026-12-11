package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.communal.web.ApiResponse;
import cn.tolim.righthand.domain.billing.BillingGateway;
import cn.tolim.righthand.request.api.BillingQuoteRequest;
import cn.tolim.righthand.request.api.MoneyView;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// Ported from Toonflow (MIT), apps/server/src/routes/multiTenant/billing/{user,release}.ts
@RestController
@RequestMapping(ApiRoutes.V1 + "/billing")
public class BillingController {

    private final BillingGateway billingGateway;

    public BillingController(BillingGateway billingGateway) {
        this.billingGateway = billingGateway;
    }

    @GetMapping("/balance")
    public MoneyView balance() {
        return MoneyView.of(billingGateway.balance());
    }

    @PostMapping("/quote")
    public MoneyView quote(@Valid @RequestBody BillingQuoteRequest request) {
        // Provider prices live in the plugin channel host; the quote only normalizes an already valid estimate.
        return MoneyView.of(Money.of(request.estimatedCost(), request.currency()));
    }

    @PostMapping("/tasks/{taskId}/release")
    public ResponseEntity<ApiResponse<Void>> release(@PathVariable("taskId") String taskId) {
        billingGateway.release(Id.of(taskId));
        return ResponseEntity.ok(ApiResponse.success());
    }
}
