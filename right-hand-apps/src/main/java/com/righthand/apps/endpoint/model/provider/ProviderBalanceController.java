package com.righthand.apps.endpoint.model.provider;

import com.righthand.model.service.provider.ModelErrorRuleService.ErrorRuleView;
import com.righthand.model.service.provider.ModelErrorRuleService.SaveErrorRuleCommand;
import com.righthand.model.service.balance.ProviderBalanceService;
import com.righthand.model.service.balance.ProviderBalanceService.BalanceChannelView;
import com.righthand.model.service.balance.ProviderBalanceService.BalanceProviderView;
import com.righthand.model.service.balance.ProviderBalanceService.BalanceSettingsCommand;
import com.righthand.model.service.balance.ProviderBalanceService.BalanceSettingsView;
import com.righthand.model.service.balance.ProviderBalanceService.BalanceSnapshotView;
import com.righthand.model.service.balance.ProviderBalanceService.DeliveryView;
import com.righthand.model.service.balance.ProviderBalanceService.IncidentView;
import com.righthand.model.service.balance.ProviderBalanceService.RecipientView;
import com.righthand.model.service.balance.ProviderBalanceService.SaveBalanceConfigCommand;
import com.righthand.model.service.balance.ProviderBalanceService.SaveRecipientCommand;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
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

@RestController
@RequestMapping(ApiPaths.API_PATH + "/provider-balance")
public class ProviderBalanceController {
    private final ProviderBalanceService service;

    public ProviderBalanceController(ProviderBalanceService service) {
        this.service = service;
    }

    @GetMapping("/settings")
    @PreAuthorize("hasAuthority('model:balance:manage')")
    public BalanceSettingsView getSettings() {
        return service.getSettings();
    }

    @PutMapping("/settings")
    @PreAuthorize("hasAuthority('model:balance:manage')")
    public BalanceSettingsView saveSettings(@Valid @RequestBody BalanceSettingsRequest request) {
        return service.saveSettings(new BalanceSettingsCommand(request.monitoringEnabled(),
                request.defaultQueryIntervalMinutes(), request.defaultForecastDays(),
                request.defaultRepeatIntervalMinutes(), request.notificationsEnabled(), request.defaultCurrency()));
    }

    @GetMapping("/providers")
    @PreAuthorize("hasAuthority('model:balance:manage')")
    public List<BalanceProviderView> listProviders() {
        return service.listProviders();
    }

    @GetMapping("/channels")
    @PreAuthorize("hasAuthority('model:balance:manage')")
    public List<BalanceChannelView> channels() {
        return service.channelCapabilities();
    }

    @PutMapping("/providers/{providerId}")
    @PreAuthorize("hasAuthority('model:balance:manage')")
    public BalanceProviderView saveProviderConfig(
            @PathVariable long providerId, @Valid @RequestBody SaveBalanceConfigRequest request) {
        return service.saveProviderConfig(providerId, toConfigCommand(request));
    }

    @PutMapping("/providers/{providerId}/notifications")
    @PreAuthorize("hasAuthority('model:balance:manage')")
    public BalanceProviderView setNotifications(
            @PathVariable long providerId, @Valid @RequestBody EnabledRequest request) {
        return service.setProviderNotifications(providerId, Boolean.TRUE.equals(request.enabled()));
    }

    @PutMapping("/providers/{providerId}/resume-official")
    @PreAuthorize("hasAuthority('model:balance:manage')")
    public BalanceProviderView resumeOfficial(@PathVariable long providerId) {
        return service.resumeOfficial(providerId);
    }

    @PostMapping("/providers/{providerId}/check")
    @PreAuthorize("hasAuthority('model:balance:manage')")
    public BalanceSnapshotView checkProvider(@PathVariable long providerId) {
        return service.checkProvider(providerId);
    }

    @GetMapping("/providers/{providerId}/snapshots")
    @PreAuthorize("hasAuthority('model:balance:manage')")
    public PageResponse<BalanceSnapshotView> snapshots(
            @PathVariable long providerId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.listSnapshots(providerId, page, size), view -> view);
    }

    @GetMapping("/recipients")
    @PreAuthorize("hasAuthority('model:balance:manage')")
    public PageResponse<RecipientView> recipients(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.listRecipients(page, size), view -> view);
    }

    @PostMapping("/recipients")
    @PreAuthorize("hasAuthority('model:balance:manage')")
    public RecipientView addRecipient(@Valid @RequestBody SaveRecipientRequest request) {
        return service.saveRecipient(toRecipientCommand(request));
    }

    @PutMapping("/recipients")
    @PreAuthorize("hasAuthority('model:balance:manage')")
    public RecipientView editRecipient(@Valid @RequestBody SaveRecipientRequest request) {
        return service.saveRecipient(toRecipientCommand(request));
    }

    @DeleteMapping("/recipients/{ids}")
    @PreAuthorize("hasAuthority('model:balance:manage')")
    public ResponseEntity<Void> removeRecipients(@PathVariable List<Long> ids) {
        service.deleteRecipients(ids);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/recipients/{recipientId}/test")
    @PreAuthorize("hasAuthority('model:balance:manage')")
    public DeliveryView testRecipient(@PathVariable long recipientId) {
        return service.testRecipient(recipientId);
    }

    @GetMapping("/incidents")
    @PreAuthorize("hasAuthority('model:balance:manage')")
    public PageResponse<IncidentView> incidents(
            @RequestParam(required = false) Long providerId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.listIncidents(providerId, status, page, size), view -> view);
    }

    @GetMapping("/deliveries")
    @PreAuthorize("hasAuthority('model:balance:manage')")
    public PageResponse<DeliveryView> deliveries(
            @RequestParam(required = false) Long incidentId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.listDeliveries(incidentId, status, page, size), view -> view);
    }

    @GetMapping("/balance-rules")
    @PreAuthorize("hasAuthority('model:balance:manage')")
    public PageResponse<ErrorRuleView> balanceRules(
            @RequestParam(required = false) String providerCode,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.listBalanceRules(providerCode, page, size), view -> view);
    }

    @PostMapping("/balance-rules")
    @PreAuthorize("hasAuthority('model:balance:manage')")
    public ErrorRuleView addBalanceRule(@Valid @RequestBody SaveErrorRuleRequest request) {
        return service.createBalanceRule(toBalanceRuleCommand(request));
    }

    @PutMapping("/balance-rules")
    @PreAuthorize("hasAuthority('model:balance:manage')")
    public ErrorRuleView editBalanceRule(@Valid @RequestBody UpdateBalanceRuleRequest request) {
        return service.updateBalanceRule(request.id(), toBalanceRuleCommand(request.rule()));
    }

    @PostMapping("/balance-rules/{ruleId}/toggle")
    @PreAuthorize("hasAuthority('model:balance:manage')")
    public ErrorRuleView toggleBalanceRule(@PathVariable long ruleId, @Valid @RequestBody EnabledRequest request) {
        return service.toggleBalanceRule(ruleId, Boolean.TRUE.equals(request.enabled()));
    }

    @DeleteMapping("/balance-rules/{ids}")
    @PreAuthorize("hasAuthority('model:balance:manage')")
    public ResponseEntity<Void> deleteBalanceRules(@PathVariable List<Long> ids) {
        for (Long id : ids) {
            service.deleteBalanceRule(id);
        }
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/incidents/{incidentId}/acknowledge")
    @PreAuthorize("hasAuthority('model:balance:manage')")
    public IncidentView acknowledge(
            @PathVariable long incidentId, @RequestBody(required = false) AcknowledgeRequest request) {
        return service.acknowledge(incidentId, request == null ? null : request.silenceMinutes());
    }

    private static SaveBalanceConfigCommand toConfigCommand(SaveBalanceConfigRequest request) {
        return new SaveBalanceConfigCommand(request.enabled(), request.apiEnabled(), request.notificationEnabled(),
                request.simulatedEnabled(), request.errorRuleEnabled(), request.forecastEnabled(), request.currency(),
                request.warningThreshold(), request.criticalThreshold(), request.recoveryThreshold(),
                request.forecastDays(), request.repeatIntervalMinutes(), request.queryIntervalMinutes(),
                request.confirmCount(), request.currentBalance(), request.simulatedBalance());
    }

    private static SaveRecipientCommand toRecipientCommand(SaveRecipientRequest request) {
        return new SaveRecipientCommand(request.id(), request.recipientName(), request.channel(),
                request.targetValue(), request.enabled(), request.dailyReportEnabled(), request.providerIds());
    }

    private static SaveErrorRuleCommand toBalanceRuleCommand(SaveErrorRuleRequest request) {
        return new SaveErrorRuleCommand(request.providerCode(), request.modelCode(), request.ruleName(),
                request.matchType(), request.matchPattern(), request.matchField(), request.caseSensitive(),
                "PROVIDER_BALANCE_INSUFFICIENT", request.userMessage(), request.priority(), request.enabled(),
                request.remark());
    }

    public record BalanceSettingsRequest(
            boolean monitoringEnabled,
            @Min(1) @Max(1440) int defaultQueryIntervalMinutes,
            @Min(1) @Max(365) int defaultForecastDays,
            @Min(1) @Max(10080) int defaultRepeatIntervalMinutes,
            boolean notificationsEnabled,
            @Size(max = 16) String defaultCurrency) {
    }

    public record SaveBalanceConfigRequest(
            Boolean enabled, Boolean apiEnabled, Boolean notificationEnabled, Boolean simulatedEnabled,
            Boolean errorRuleEnabled, Boolean forecastEnabled, @Size(max = 16) String currency,
            @DecimalMin("0") BigDecimal warningThreshold, @DecimalMin("0") BigDecimal criticalThreshold,
            @DecimalMin("0") BigDecimal recoveryThreshold, @Min(1) @Max(365) Integer forecastDays,
            @Min(1) @Max(10080) Integer repeatIntervalMinutes, @Min(1) @Max(1440) Integer queryIntervalMinutes,
            @Min(1) @Max(20) Integer confirmCount, BigDecimal currentBalance, BigDecimal simulatedBalance) {
    }

    public record SaveRecipientRequest(
            @Positive Long id,
            @NotBlank @Size(max = 64) String recipientName,
            @NotBlank @Size(max = 16) String channel,
            @NotBlank @Size(max = 255) String targetValue,
            Boolean enabled,
            Boolean dailyReportEnabled,
            List<@NotNull @Positive Long> providerIds) {
    }

    public record SaveErrorRuleRequest(
            @Size(max = 64) String providerCode,
            @Size(max = 128) String modelCode,
            @NotBlank @Size(max = 128) String ruleName,
            @NotBlank @Size(max = 32) String matchType,
            @NotBlank String matchPattern,
            @Size(max = 64) String matchField,
            Boolean caseSensitive,
            @Size(max = 255) String userMessage,
            @Min(0) @Max(1000000) Integer priority,
            Boolean enabled,
            @Size(max = 500) String remark) {
    }

    public record UpdateBalanceRuleRequest(@NotNull @Positive Long id, @NotNull @Valid SaveErrorRuleRequest rule) {
    }

    public record EnabledRequest(@NotNull Boolean enabled) {
    }

    public record AcknowledgeRequest(@Min(0) @Max(525600) Integer silenceMinutes) {
    }
}
