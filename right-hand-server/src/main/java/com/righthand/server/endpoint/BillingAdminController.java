package com.righthand.server.endpoint;

import com.righthand.billing.service.BillingAccountAdminService;
import com.righthand.billing.service.BillingAccountAdminView;
import com.righthand.billing.service.BillingAccountDetailView;
import com.righthand.billing.service.BillingAccountSummaryView;
import com.righthand.billing.service.BillingLedgerFilter;
import com.righthand.billing.service.BillingLedgerQueryService;
import com.righthand.billing.service.BillingPriceMultiplierView;
import com.righthand.billing.service.BillingPricingService;
import com.righthand.billing.service.BillingQuoteService;
import com.righthand.billing.service.BillingQuoteView;
import com.righthand.billing.service.EffectiveMultiplierView;
import com.righthand.billing.service.LedgerEntryView;
import com.righthand.billing.service.SaveBillingMultiplierCommand;
import com.righthand.identity.service.IdentityService;
import com.righthand.server.api.ApiPaths;
import com.righthand.server.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/admin/billing")
public class BillingAdminController {
    private final BillingPricingService pricingService;
    private final BillingQuoteService quoteService;
    private final BillingAccountAdminService accountAdminService;
    private final BillingLedgerQueryService ledgerQueryService;
    private final IdentityService identityService;

    public BillingAdminController(
            BillingPricingService pricingService,
            BillingQuoteService quoteService,
            BillingAccountAdminService accountAdminService,
            BillingLedgerQueryService ledgerQueryService,
            IdentityService identityService) {
        this.pricingService = pricingService;
        this.quoteService = quoteService;
        this.accountAdminService = accountAdminService;
        this.ledgerQueryService = ledgerQueryService;
        this.identityService = identityService;
    }

    @PostMapping("/multipliers")
    @PreAuthorize("hasAuthority('billing:manage')")
    public ResponseEntity<PriceMultiplierResponse> createMultiplier(
            @Valid @RequestBody SaveMultiplierRequest request) {
        BillingPriceMultiplierView view = pricingService.create(
                identityService.currentPrincipal().id(), toCommand(request));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{multiplierId}")
                .buildAndExpand(view.id())
                .toUri();
        return ResponseEntity.created(location).body(PriceMultiplierResponse.from(view));
    }

    @PutMapping("/multipliers/{multiplierId}")
    @PreAuthorize("hasAuthority('billing:manage')")
    public PriceMultiplierResponse updateMultiplier(
            @PathVariable long multiplierId,
            @Valid @RequestBody SaveMultiplierRequest request) {
        return PriceMultiplierResponse.from(pricingService.update(multiplierId, toCommand(request)));
    }

    @GetMapping("/multipliers")
    @PreAuthorize("hasAuthority('billing:manage')")
    public PageResponse<PriceMultiplierResponse> listMultipliers(
            @RequestParam(required = false) String scopeType,
            @RequestParam(required = false) String scopeValue,
            @RequestParam(required = false) Boolean enabled,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                pricingService.list(scopeType, scopeValue, enabled, page, size),
                PriceMultiplierResponse::from);
    }

    @GetMapping("/multipliers/effective")
    @PreAuthorize("hasAuthority('billing:manage')")
    public EffectiveMultiplierResponse effectiveMultiplier(
            @RequestParam String modelCode,
            @RequestParam(required = false) String capability,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant at) {
        EffectiveMultiplierView view = pricingService.resolveEffective(capability, modelCode, at);
        return new EffectiveMultiplierResponse(
                view.multiplier(), view.ruleId(), view.scopeType(), view.scopeValue());
    }

    @GetMapping("/multipliers/{multiplierId}")
    @PreAuthorize("hasAuthority('billing:manage')")
    public PriceMultiplierResponse getMultiplier(@PathVariable long multiplierId) {
        return PriceMultiplierResponse.from(pricingService.get(multiplierId));
    }

    @DeleteMapping("/multipliers/{multiplierId}")
    @PreAuthorize("hasAuthority('billing:manage')")
    public ResponseEntity<Void> deleteMultiplier(@PathVariable long multiplierId) {
        pricingService.delete(multiplierId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/preview")
    @PreAuthorize("hasAuthority('billing:manage')")
    public BillingQuoteController.QuoteResponse preview(@Valid @RequestBody BillingPreviewRequest request) {
        BillingQuoteView view = quoteService.preview(
                request.modelCode(),
                request.capability(),
                request.quantity(),
                request.unitCostOverride(),
                request.multiplierOverride(),
                request.effectiveAt());
        return BillingQuoteController.QuoteResponse.from(view);
    }

    @GetMapping("/accounts")
    @PreAuthorize("hasAuthority('billing:manage')")
    public PageResponse<AdminAccountResponse> accounts(
            @RequestParam(required = false) Long userId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                accountAdminService.listAccounts(userId, page, size), AdminAccountResponse::from);
    }

    @GetMapping("/accounts/{userId}")
    @PreAuthorize("hasAuthority('billing:manage')")
    public AdminAccountDetailResponse accountDetail(@PathVariable long userId) {
        return AdminAccountDetailResponse.from(accountAdminService.getAccount(userId));
    }

    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('billing:manage')")
    public AdminAccountSummaryResponse summary() {
        return AdminAccountSummaryResponse.from(accountAdminService.summary());
    }

    @GetMapping("/balance-logs")
    @PreAuthorize("hasAuthority('billing:manage')")
    public PageResponse<AdminBalanceLogResponse> balanceLogs(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String bizType,
            @RequestParam(required = false) String changeType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                ledgerQueryService.ledgerForAdmin(
                        userId, new BillingLedgerFilter(bizType, changeType, from, to), page, size),
                AdminBalanceLogResponse::from);
    }

    private static SaveBillingMultiplierCommand toCommand(SaveMultiplierRequest request) {
        return new SaveBillingMultiplierCommand(
                request.scopeType(),
                request.scopeValue(),
                request.multiplier(),
                request.effectiveFrom(),
                request.effectiveTo(),
                request.priority(),
                request.enabled(),
                request.description());
    }

    public record SaveMultiplierRequest(
            @NotBlank @Size(max = 16) String scopeType,
            @Size(max = 128) String scopeValue,
            @NotNull @DecimalMin("0.0001") @Digits(integer = 8, fraction = 4) BigDecimal multiplier,
            Instant effectiveFrom,
            Instant effectiveTo,
            @Min(0) @Max(1000000) Integer priority,
            Boolean enabled,
            @Size(max = 255) String description) {
    }

    public record PriceMultiplierResponse(
            long id,
            String scopeType,
            String scopeValue,
            BigDecimal multiplier,
            Instant effectiveFrom,
            Instant effectiveTo,
            int priority,
            boolean enabled,
            String description,
            long createdBy,
            Instant createdAt,
            Instant updatedAt,
            boolean effectiveNow) {
        static PriceMultiplierResponse from(BillingPriceMultiplierView view) {
            return new PriceMultiplierResponse(
                    view.id(),
                    view.scopeType(),
                    view.scopeValue(),
                    view.multiplier(),
                    view.effectiveFrom(),
                    view.effectiveTo(),
                    view.priority(),
                    view.enabled(),
                    view.description(),
                    view.createdBy(),
                    view.createdAt(),
                    view.updatedAt(),
                    view.effectiveNow());
        }
    }

    public record EffectiveMultiplierResponse(
            BigDecimal multiplier, Long ruleId, String scopeType, String scopeValue) {
    }

    public record BillingPreviewRequest(
            @NotBlank @Size(max = 128) String modelCode,
            @Size(max = 32) String capability,
            @Min(1) @Max(1000) Integer quantity,
            @DecimalMin("0") @Digits(integer = 14, fraction = 4) BigDecimal unitCostOverride,
            @DecimalMin("0.0001") @Digits(integer = 8, fraction = 4) BigDecimal multiplierOverride,
            Instant effectiveAt) {
    }

    public record AdminAccountResponse(
            long userId,
            BigDecimal availableBalance,
            BigDecimal frozenBalance,
            BigDecimal totalBalance,
            long version,
            Instant createdAt,
            Instant updatedAt) {
        static AdminAccountResponse from(BillingAccountAdminView view) {
            return new AdminAccountResponse(
                    view.userId(),
                    view.availableBalance(),
                    view.frozenBalance(),
                    view.totalBalance(),
                    view.version(),
                    view.createdAt(),
                    view.updatedAt());
        }
    }

    public record AdminAccountDetailResponse(
            AdminAccountResponse account,
            long ledgerEntryCount,
            long quoteCount,
            long adjustmentCount,
            long refundCount,
            BigDecimal frozenAmount,
            BigDecimal settledAmount,
            BigDecimal refundedAmount,
            BigDecimal adjustedAmount,
            BigDecimal netConsumedAmount,
            Instant firstLedgerAt,
            Instant lastLedgerAt) {
        static AdminAccountDetailResponse from(BillingAccountDetailView view) {
            return new AdminAccountDetailResponse(
                    AdminAccountResponse.from(view.account()),
                    view.ledgerEntryCount(),
                    view.quoteCount(),
                    view.adjustmentCount(),
                    view.refundCount(),
                    view.frozenAmount(),
                    view.settledAmount(),
                    view.refundedAmount(),
                    view.adjustedAmount(),
                    view.netConsumedAmount(),
                    view.firstLedgerAt(),
                    view.lastLedgerAt());
        }
    }

    public record AdminAccountSummaryResponse(
            long accountCount,
            BigDecimal totalAvailableBalance,
            BigDecimal totalFrozenBalance,
            BigDecimal totalBalance,
            long positiveAvailableAccountCount,
            long frozenAccountCount,
            Instant generatedAt) {
        static AdminAccountSummaryResponse from(BillingAccountSummaryView view) {
            return new AdminAccountSummaryResponse(
                    view.accountCount(),
                    view.totalAvailableBalance(),
                    view.totalFrozenBalance(),
                    view.totalBalance(),
                    view.positiveAvailableAccountCount(),
                    view.frozenAccountCount(),
                    view.generatedAt());
        }
    }

    public record AdminBalanceLogResponse(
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
        static AdminBalanceLogResponse from(LedgerEntryView view) {
            return new AdminBalanceLogResponse(
                    view.id(),
                    view.userId(),
                    view.traceId(),
                    view.changeType(),
                    view.amount(),
                    view.availableBefore(),
                    view.availableAfter(),
                    view.frozenBefore(),
                    view.frozenAfter(),
                    view.bizType(),
                    view.bizId(),
                    view.reason(),
                    view.operatorUserId(),
                    view.createdAt());
        }
    }
}
