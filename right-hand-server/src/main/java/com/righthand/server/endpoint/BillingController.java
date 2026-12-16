package com.righthand.server.endpoint;

import com.righthand.billing.service.AccountView;
import com.righthand.billing.service.BillingLedgerFilter;
import com.righthand.billing.service.BillingLedgerQueryService;
import com.righthand.billing.service.BillingService;
import com.righthand.billing.service.LedgerEntryView;
import com.righthand.identity.service.IdentityService;
import com.righthand.server.api.ApiPaths;
import com.righthand.server.api.PageResponse;
import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/billing")
public class BillingController {
    private final BillingService billingService;
    private final BillingLedgerQueryService ledgerQueryService;
    private final IdentityService identityService;

    public BillingController(
            BillingService billingService,
            BillingLedgerQueryService ledgerQueryService,
            IdentityService identityService) {
        this.billingService = billingService;
        this.ledgerQueryService = ledgerQueryService;
        this.identityService = identityService;
    }

    @GetMapping("/account")
    @PreAuthorize("hasAuthority('billing:read')")
    public AccountResponse account() {
        AccountView account = billingService.getAccount(identityService.currentPrincipal().id());
        return new AccountResponse(account.userId(), account.availableBalance(), account.frozenBalance());
    }

    @GetMapping("/ledger")
    @PreAuthorize("hasAuthority('billing:read')")
    public PageResponse<LedgerEntryResponse> ledger(
            @RequestParam(required = false) String bizType,
            @RequestParam(required = false) String changeType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                ledgerQueryService.ledger(
                        identityService.currentPrincipal().id(),
                        new BillingLedgerFilter(bizType, changeType, from, to),
                        page,
                        size),
                BillingController::toLedgerResponse);
    }

    private static LedgerEntryResponse toLedgerResponse(LedgerEntryView entry) {
        return new LedgerEntryResponse(
                entry.id(),
                entry.userId(),
                entry.traceId(),
                entry.changeType(),
                entry.amount(),
                entry.availableBefore(),
                entry.availableAfter(),
                entry.frozenBefore(),
                entry.frozenAfter(),
                entry.bizType(),
                entry.bizId(),
                entry.reason(),
                entry.operatorUserId(),
                entry.createdAt());
    }

    public record AccountResponse(long userId, BigDecimal availableBalance, BigDecimal frozenBalance) {
    }

    public record LedgerEntryResponse(
            long id,
            long userId,
            String traceId,
            String changeType,
            BigDecimal amount,
            BigDecimal availableBefore,
            BigDecimal availableAfter,
            BigDecimal frozenBefore,
            BigDecimal frozenAfter,
            String bizType,
            long bizId,
            String reason,
            Long operatorUserId,
            Instant createdAt) {
    }
}
