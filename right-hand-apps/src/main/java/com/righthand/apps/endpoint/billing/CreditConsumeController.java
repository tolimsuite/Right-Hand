package com.righthand.apps.endpoint.billing;

import com.righthand.billing.service.ledger.BillingLedgerQueryService;
import com.righthand.billing.service.quote.CreditConsumeView;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/billing")
public class CreditConsumeController {
    private final BillingLedgerQueryService ledgerQueryService;
    private final IdentityService identityService;

    public CreditConsumeController(
            BillingLedgerQueryService ledgerQueryService, IdentityService identityService) {
        this.ledgerQueryService = ledgerQueryService;
        this.identityService = identityService;
    }

    @GetMapping("/credit-consume")
    @PreAuthorize("hasAuthority('billing:read')")
    public PageResponse<CreditConsumeResponse> creditConsume(
            @RequestParam(required = false) String bizType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                ledgerQueryService.creditConsume(
                        identityService.currentPrincipal().id(), bizType, from, to, page, size),
                CreditConsumeController::toResponse);
    }

    private static CreditConsumeResponse toResponse(CreditConsumeView view) {
        return new CreditConsumeResponse(
                view.userId(),
                view.bizType(),
                view.bizId(),
                view.latestTraceId(),
                view.traceIds(),
                view.entryCount(),
                view.frozenAmount(),
                view.settledAmount(),
                view.refundedAmount(),
                view.adjustedAmount(),
                view.netChangeAmount(),
                view.netConsumedAmount(),
                view.firstAt(),
                view.lastAt());
    }

    public record CreditConsumeResponse(
            long userId,
            String bizType,
            long bizId,
            String latestTraceId,
            List<String> traceIds,
            int entryCount,
            BigDecimal frozenAmount,
            BigDecimal settledAmount,
            BigDecimal refundedAmount,
            BigDecimal adjustedAmount,
            BigDecimal netChangeAmount,
            BigDecimal netConsumedAmount,
            Instant firstAt,
            Instant lastAt) {
    }
}
