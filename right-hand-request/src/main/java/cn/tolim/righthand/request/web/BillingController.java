package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.communal.web.ApiResponse;
import cn.tolim.righthand.domain.billing.BillingGateway;
import cn.tolim.righthand.ops.TaskLedger;
import cn.tolim.righthand.ops.TaskLedgerQuery;
import cn.tolim.righthand.ops.pricing.PricingEngine;
import cn.tolim.righthand.ops.pricing.PricingRulesLoader;
import cn.tolim.righthand.request.api.BillingCreditRequest;
import cn.tolim.righthand.request.api.BillingLedgerView;
import cn.tolim.righthand.request.api.BillingQuoteRequest;
import cn.tolim.righthand.request.api.MoneyView;
import cn.tolim.righthand.request.api.PricingQuoteRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

// Ported from Toonflow (MIT), apps/server/src/routes/multiTenant/billing/{user,release}.ts
@RestController
@RequestMapping(ApiRoutes.V1 + "/billing")
public class BillingController {

    private final BillingGateway billingGateway;
    private final TaskLedgerQuery taskLedgerQuery;
    private final PricingEngine pricingEngine;

    @Autowired
    public BillingController(BillingGateway billingGateway, TaskLedgerQuery taskLedgerQuery) {
        this(billingGateway, taskLedgerQuery, new PricingEngine(new PricingRulesLoader().loadDefault()));
    }

    BillingController(BillingGateway billingGateway, TaskLedgerQuery taskLedgerQuery, PricingEngine pricingEngine) {
        this.billingGateway = billingGateway;
        this.taskLedgerQuery = taskLedgerQuery;
        this.pricingEngine = pricingEngine;
    }

    @GetMapping("/balance")
    public MoneyView balance() {
        return MoneyView.of(billingGateway.balance());
    }

    @PostMapping("/credit")
    public MoneyView credit(@Valid @RequestBody BillingCreditRequest request) {
        billingGateway.credit(request.reference(), Money.of(request.amount(), request.currency()));
        return MoneyView.of(billingGateway.balance());
    }

    @GetMapping("/tasks/{taskId}")
    public BillingLedgerView ledger(@PathVariable("taskId") String taskId) {
        return taskLedgerQuery.findTaskLedger(Id.of(taskId))
                .map(BillingController::toView)
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, taskId));
    }

    @PostMapping("/quote")
    public MoneyView quote(@Valid @RequestBody BillingQuoteRequest request) {
        // Provider prices live in the plugin channel host; the quote only normalizes an already valid estimate.
        return MoneyView.of(Money.of(request.estimatedCost(), request.currency()));
    }

    @PostMapping("/pricing/quote")
    public MoneyView pricingQuote(@Valid @RequestBody PricingQuoteRequest request) {
        return MoneyView.of(pricingEngine.quote(request.toQuote()));
    }

    @PostMapping("/tasks/{taskId}/release")
    public ResponseEntity<ApiResponse<Void>> release(@PathVariable("taskId") String taskId) {
        billingGateway.release(Id.of(taskId));
        return ResponseEntity.ok(ApiResponse.success());
    }

    private static BillingLedgerView toView(TaskLedger ledger) {
        return new BillingLedgerView(ledger.taskId().value(), ledger.ledgerId().value(), ledger.state().name(),
                BigDecimal.valueOf(ledger.amountMinor()).movePointLeft(Money.SCALE).toPlainString(),
                ledger.currency());
    }
}
