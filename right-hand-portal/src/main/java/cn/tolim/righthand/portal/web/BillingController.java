package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.domain.billing.BillingGateway;
import cn.tolim.righthand.ops.TaskLedger;
import cn.tolim.righthand.ops.TaskLedgerQuery;
import cn.tolim.righthand.ops.pricing.PricingEngine;
import cn.tolim.righthand.ops.pricing.PricingRulesLoader;
import cn.tolim.righthand.request.dto.BillingLedgerView;
import cn.tolim.righthand.request.dto.BillingQuoteRequest;
import cn.tolim.righthand.request.dto.MoneyView;
import cn.tolim.righthand.request.dto.PricingQuoteRequest;
import cn.tolim.righthand.request.web.ApiRoutes;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

@RestController
@RequestMapping(ApiRoutes.BILLING)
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

    @Operation(summary = "查询账户余额")
    @GetMapping("/balance")
    public MoneyView balance() {
        return MoneyView.of(billingGateway.balance());
    }

    @Operation(summary = "查询任务计费流水")
    @GetMapping("/tasks/{taskId}")
    public BillingLedgerView ledger(@PathVariable("taskId") String taskId) {
        return taskLedgerQuery.findTaskLedger(Id.of(taskId))
                .map(BillingController::toView)
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, taskId));
    }

    @Operation(summary = "归一化费用估算结果")
    @PostMapping("/quote")
    public MoneyView quote(@Valid @RequestBody BillingQuoteRequest request) {
        // Provider prices live in the plugin channel host; the quote only normalizes an already valid estimate.
        return MoneyView.of(Money.of(request.estimatedCost(), request.currency()));
    }

    @Operation(summary = "按计价规则生成报价")
    @PostMapping("/pricing/quote")
    public MoneyView pricingQuote(@Valid @RequestBody PricingQuoteRequest request) {
        return MoneyView.of(pricingEngine.quote(request.toQuote()));
    }

    private static BillingLedgerView toView(TaskLedger ledger) {
        return new BillingLedgerView(ledger.taskId().value(), ledger.ledgerId().value(), ledger.state().name(),
                BigDecimal.valueOf(ledger.amountMinor()).movePointLeft(Money.SCALE).toPlainString(),
                ledger.currency());
    }
}
