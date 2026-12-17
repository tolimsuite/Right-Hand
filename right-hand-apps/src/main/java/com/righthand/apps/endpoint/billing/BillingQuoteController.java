package com.righthand.apps.endpoint.billing;

import com.righthand.billing.service.quote.BillingQuoteLineView;
import com.righthand.billing.service.quote.BillingQuoteService;
import com.righthand.billing.service.quote.BillingQuoteView;
import com.righthand.communal.page.PageResult;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/billing")
public class BillingQuoteController {
    private final BillingQuoteService quoteService;
    private final IdentityService identityService;

    public BillingQuoteController(BillingQuoteService quoteService, IdentityService identityService) {
        this.quoteService = quoteService;
        this.identityService = identityService;
    }

    @PostMapping("/quote")
    @PreAuthorize("hasAuthority('billing:quote')")
    public QuoteResponse quote(@Valid @RequestBody QuoteRequest request) {
        BillingQuoteView view = quoteService.quote(
                identityService.currentPrincipal().id(),
                request.modelCode(),
                request.capability(),
                request.quantity());
        return QuoteResponse.from(view);
    }

    @GetMapping("/quotes")
    @PreAuthorize("hasAuthority('billing:quote')")
    public PageResponse<QuoteResponse> quotes(
            @RequestParam(required = false) String modelCode,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        PageResult<BillingQuoteView> result = quoteService.listQuotes(
                identityService.currentPrincipal().id(), modelCode, page, size);
        return PageResponse.from(result, QuoteResponse::from);
    }

    public record QuoteRequest(
            @NotBlank @Size(max = 128) String modelCode,
            @Size(max = 32) String capability,
            @Min(1) @Max(1000) Integer quantity) {
    }

    public record QuoteLineResponse(
            String code, String label, int quantity, BigDecimal unitAmount, BigDecimal amount) {
        static QuoteLineResponse from(BillingQuoteLineView view) {
            return new QuoteLineResponse(
                    view.code(), view.label(), view.quantity(), view.unitAmount(), view.amount());
        }
    }

    public record QuoteResponse(
            Long id,
            Long userId,
            Instant createdAt,
            long modelId,
            String modelCode,
            String modelDisplayName,
            String capability,
            int quantity,
            BigDecimal unitCost,
            BigDecimal multiplier,
            Long multiplierRuleId,
            BigDecimal unitPrice,
            BigDecimal baseAmount,
            BigDecimal multiplierAdjustment,
            BigDecimal amount,
            BigDecimal preHoldAmount,
            boolean free,
            boolean persisted,
            List<QuoteLineResponse> breakdown) {
        public static QuoteResponse from(BillingQuoteView view) {
            return new QuoteResponse(
                    view.id(),
                    view.userId(),
                    view.createdAt(),
                    view.modelId(),
                    view.modelCode(),
                    view.modelDisplayName(),
                    view.capability(),
                    view.quantity(),
                    view.unitCost(),
                    view.multiplier(),
                    view.multiplierRuleId(),
                    view.unitPrice(),
                    view.baseAmount(),
                    view.multiplierAdjustment(),
                    view.amount(),
                    view.preHoldAmount(),
                    view.free(),
                    view.persisted(),
                    view.breakdown().stream().map(QuoteLineResponse::from).toList());
        }
    }
}
