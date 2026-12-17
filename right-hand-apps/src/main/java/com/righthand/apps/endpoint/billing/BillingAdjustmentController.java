package com.righthand.apps.endpoint.billing;

import com.righthand.billing.service.adjustment.BillingAdjustmentOutcome;
import com.righthand.billing.service.adjustment.BillingAdjustmentService;
import com.righthand.billing.service.adjustment.BillingAdjustmentView;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/mgt/billing/adjustments")
public class BillingAdjustmentController {
    private final BillingAdjustmentService adjustmentService;
    private final IdentityService identityService;

    public BillingAdjustmentController(
            BillingAdjustmentService adjustmentService, IdentityService identityService) {
        this.adjustmentService = adjustmentService;
        this.identityService = identityService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('billing:adjust')")
    public ResponseEntity<AdjustmentResponse> createAdjustment(
            @Valid @RequestBody CreateAdjustmentRequest request) {
        BillingAdjustmentOutcome outcome = adjustmentService.adjust(
                identityService.currentPrincipal().id(),
                request.userId(),
                request.direction(),
                request.amount(),
                request.reason(),
                request.idempotencyKey());
        AdjustmentResponse body = AdjustmentResponse.from(outcome.adjustment());
        if (!outcome.created()) {
            return ResponseEntity.ok(body);
        }
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{adjustmentId}")
                .buildAndExpand(outcome.adjustment().id())
                .toUri();
        return ResponseEntity.created(location).body(body);
    }

    @GetMapping
    @PreAuthorize("hasAuthority('billing:adjust')")
    public PageResponse<AdjustmentResponse> listAdjustments(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) Long operatorUserId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                adjustmentService.list(userId, operatorUserId, page, size),
                AdjustmentResponse::from);
    }

    @GetMapping("/{adjustmentId}")
    @PreAuthorize("hasAuthority('billing:adjust')")
    public AdjustmentResponse getAdjustment(@PathVariable long adjustmentId) {
        return AdjustmentResponse.from(adjustmentService.get(adjustmentId));
    }

    public record CreateAdjustmentRequest(
            @NotNull @Positive Long userId,
            @NotBlank @Size(max = 16) String direction,
            @NotNull @DecimalMin("0.0001") @Digits(integer = 14, fraction = 4) BigDecimal amount,
            @NotBlank @Size(max = 255) String reason,
            @Size(max = 64) String idempotencyKey) {
    }

    public record AdjustmentResponse(
            long id,
            long userId,
            String traceId,
            String direction,
            BigDecimal amount,
            String reason,
            long operatorUserId,
            String idempotencyKey,
            BigDecimal availableBefore,
            BigDecimal availableAfter,
            Instant createdAt) {
        static AdjustmentResponse from(BillingAdjustmentView view) {
            return new AdjustmentResponse(
                    view.id(),
                    view.userId(),
                    view.traceId(),
                    view.direction(),
                    view.amount(),
                    view.reason(),
                    view.operatorUserId(),
                    view.idempotencyKey(),
                    view.availableBefore(),
                    view.availableAfter(),
                    view.createdAt());
        }
    }
}
