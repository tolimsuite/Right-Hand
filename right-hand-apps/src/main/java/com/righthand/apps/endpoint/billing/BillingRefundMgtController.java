package com.righthand.apps.endpoint.billing;

import com.righthand.billing.service.refund.BillingRefundService;
import com.righthand.billing.service.refund.BillingRefundView;
import com.righthand.billing.service.refund.FailureRefundPreviewView;
import com.righthand.billing.service.refund.FailureRefundResultView;
import com.righthand.billing.service.refund.FailureRefundTracePreviewView;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
@RequestMapping(ApiPaths.API_PATH + "/mgt/billing")
public class BillingRefundMgtController {
    private final BillingRefundService refundService;
    private final IdentityService identityService;

    public BillingRefundMgtController(
            BillingRefundService refundService, IdentityService identityService) {
        this.refundService = refundService;
        this.identityService = identityService;
    }

    @GetMapping("/failure-refunds/preview")
    @PreAuthorize("hasAuthority('billing:refund')")
    public FailureRefundPreviewResponse previewFailureRefund(
            @RequestParam(required = false) String bizType,
            @RequestParam(required = false) Long bizId,
            @RequestParam(required = false) String traceId) {
        return FailureRefundPreviewResponse.from(
                refundService.previewFailureRefund(bizType, bizId, traceId));
    }

    @PostMapping("/failure-refunds")
    @PreAuthorize("hasAuthority('billing:refund')")
    public FailureRefundResultResponse refundFailure(
            @Valid @RequestBody FailureRefundRequest request) {
        return FailureRefundResultResponse.from(refundService.refundFailure(
                identityService.currentPrincipal().id(),
                request.bizType(),
                request.bizId(),
                request.traceId(),
                request.expectedAmount(),
                request.reason()));
    }

    @GetMapping("/text-failure-refunds/preview")
    @PreAuthorize("hasAuthority('billing:refund')")
    public FailureRefundPreviewResponse previewTextFailureRefund(@RequestParam String traceId) {
        return FailureRefundPreviewResponse.from(
                refundService.previewTextFailureRefund(traceId));
    }

    @PostMapping("/text-failure-refunds")
    @PreAuthorize("hasAuthority('billing:refund')")
    public FailureRefundResultResponse refundTextFailure(
            @Valid @RequestBody TextFailureRefundRequest request) {
        return FailureRefundResultResponse.from(refundService.refundTextFailure(
                identityService.currentPrincipal().id(),
                request.traceId(),
                request.expectedAmount(),
                request.reason()));
    }

    @GetMapping("/refunds")
    @PreAuthorize("hasAuthority('billing:refund')")
    public PageResponse<RefundRecordResponse> listRefunds(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String bizType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                refundService.list(userId, bizType, page, size), RefundRecordResponse::from);
    }

    public record FailureRefundRequest(
            @Size(max = 32) String bizType,
            Long bizId,
            @Size(max = 64) String traceId,
            @NotNull @DecimalMin("0.0001") @Digits(integer = 14, fraction = 4) BigDecimal expectedAmount,
            @NotBlank @Size(max = 255) String reason,
            @NotNull @AssertTrue Boolean confirmed) {
    }

    public record TextFailureRefundRequest(
            @NotBlank @Size(max = 64) String traceId,
            @NotNull @DecimalMin("0.0001") @Digits(integer = 14, fraction = 4) BigDecimal expectedAmount,
            @NotBlank @Size(max = 255) String reason,
            @NotNull @AssertTrue Boolean confirmed) {
    }

    public record FailureRefundTracePreviewResponse(
            String traceId,
            long userId,
            BigDecimal frozenAmount,
            BigDecimal settledAmount,
            BigDecimal refundedAmount,
            BigDecimal outstandingFrozenAmount,
            BigDecimal netConsumedAmount,
            BigDecimal eligibleAmount,
            String refundKind) {
        static FailureRefundTracePreviewResponse from(FailureRefundTracePreviewView view) {
            return new FailureRefundTracePreviewResponse(
                    view.traceId(),
                    view.userId(),
                    view.frozenAmount(),
                    view.settledAmount(),
                    view.refundedAmount(),
                    view.outstandingFrozenAmount(),
                    view.netConsumedAmount(),
                    view.eligibleAmount(),
                    view.refundKind());
        }
    }

    public record FailureRefundPreviewResponse(
            long userId,
            String bizType,
            long bizId,
            BigDecimal frozenAmount,
            BigDecimal settledAmount,
            BigDecimal refundedAmount,
            BigDecimal outstandingFrozenAmount,
            BigDecimal netConsumedAmount,
            BigDecimal eligibleAmount,
            String refundKind,
            List<FailureRefundTracePreviewResponse> traces) {
        static FailureRefundPreviewResponse from(FailureRefundPreviewView view) {
            return new FailureRefundPreviewResponse(
                    view.userId(),
                    view.bizType(),
                    view.bizId(),
                    view.frozenAmount(),
                    view.settledAmount(),
                    view.refundedAmount(),
                    view.outstandingFrozenAmount(),
                    view.netConsumedAmount(),
                    view.eligibleAmount(),
                    view.refundKind(),
                    view.traces().stream().map(FailureRefundTracePreviewResponse::from).toList());
        }
    }

    public record RefundRecordResponse(
            long id,
            long userId,
            String bizType,
            long bizId,
            String sourceTraceId,
            String refundTraceId,
            String kind,
            BigDecimal amount,
            String reason,
            long operatorUserId,
            Instant createdAt) {
        static RefundRecordResponse from(BillingRefundView view) {
            return new RefundRecordResponse(
                    view.id(),
                    view.userId(),
                    view.bizType(),
                    view.bizId(),
                    view.sourceTraceId(),
                    view.refundTraceId(),
                    view.kind(),
                    view.amount(),
                    view.reason(),
                    view.operatorUserId(),
                    view.createdAt());
        }
    }

    public record FailureRefundResultResponse(
            long userId,
            String bizType,
            long bizId,
            BigDecimal totalRefundedAmount,
            List<RefundRecordResponse> refunds) {
        static FailureRefundResultResponse from(FailureRefundResultView view) {
            return new FailureRefundResultResponse(
                    view.userId(),
                    view.bizType(),
                    view.bizId(),
                    view.totalRefundedAmount(),
                    view.refunds().stream().map(RefundRecordResponse::from).toList());
        }
    }
}
