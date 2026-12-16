package com.righthand.model.service;

import com.righthand.communal.page.PageResult;
import com.righthand.identity.service.IdentityService;
import com.righthand.model.infrastructure.persistence.ModelBalanceConfigEntity;
import com.righthand.model.infrastructure.persistence.ModelBalanceConfigRepository;
import com.righthand.model.infrastructure.persistence.ModelBalanceDeliveryEntity;
import com.righthand.model.infrastructure.persistence.ModelBalanceDeliveryRepository;
import com.righthand.model.infrastructure.persistence.ModelBalanceIncidentEntity;
import com.righthand.model.infrastructure.persistence.ModelBalanceIncidentRepository;
import com.righthand.model.infrastructure.persistence.ModelBalanceRecipientEntity;
import com.righthand.model.infrastructure.persistence.ModelBalanceRecipientRepository;
import com.righthand.model.infrastructure.persistence.ModelBalanceSnapshotEntity;
import com.righthand.model.infrastructure.persistence.ModelBalanceSnapshotRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import com.righthand.model.infrastructure.persistence.ModelSettingEntity;
import com.righthand.model.infrastructure.persistence.ModelSettingRepository;
import com.righthand.model.service.ModelErrorRuleService.ErrorRuleView;
import com.righthand.model.service.ModelErrorRuleService.SaveErrorRuleCommand;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class ProviderBalanceService {
    private static final String SETTINGS_KEY = "provider-balance.settings";
    private static final String BALANCE_ERROR_CODE = "PROVIDER_BALANCE_INSUFFICIENT";
    private static final Set<String> RECIPIENT_CHANNELS = Set.of("EMAIL", "SMS", "WEBHOOK");

    private final ModelProviderRepository providerRepository;
    private final ModelBalanceConfigRepository configRepository;
    private final ModelBalanceRecipientRepository recipientRepository;
    private final ModelBalanceSnapshotRepository snapshotRepository;
    private final ModelBalanceIncidentRepository incidentRepository;
    private final ModelBalanceDeliveryRepository deliveryRepository;
    private final ModelSettingRepository settingRepository;
    private final ModelErrorRuleService errorRuleService;
    private final IdentityService identityService;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public ProviderBalanceService(
            ModelProviderRepository providerRepository,
            ModelBalanceConfigRepository configRepository,
            ModelBalanceRecipientRepository recipientRepository,
            ModelBalanceSnapshotRepository snapshotRepository,
            ModelBalanceIncidentRepository incidentRepository,
            ModelBalanceDeliveryRepository deliveryRepository,
            ModelSettingRepository settingRepository,
            ModelErrorRuleService errorRuleService,
            IdentityService identityService,
            ObjectMapper objectMapper,
            Clock clock) {
        this.providerRepository = providerRepository;
        this.configRepository = configRepository;
        this.recipientRepository = recipientRepository;
        this.snapshotRepository = snapshotRepository;
        this.incidentRepository = incidentRepository;
        this.deliveryRepository = deliveryRepository;
        this.settingRepository = settingRepository;
        this.errorRuleService = errorRuleService;
        this.identityService = identityService;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public BalanceSettingsView getSettings() {
        ModelSettingEntity setting = settingRepository.findBySettingKey(SETTINGS_KEY).orElse(null);
        if (setting == null || !StringUtils.hasText(setting.getSettingValue())) {
            return defaultSettings();
        }
        try {
            return objectMapper.readValue(setting.getSettingValue(), BalanceSettingsView.class);
        } catch (JacksonException exception) {
            return defaultSettings();
        }
    }

    @Transactional
    public BalanceSettingsView saveSettings(BalanceSettingsCommand command) {
        String currency = StringUtils.hasText(command.defaultCurrency()) ? command.defaultCurrency().trim().toUpperCase() : "CNY";
        if (command.defaultQueryIntervalMinutes() < 1 || command.defaultForecastDays() < 1
                || command.defaultRepeatIntervalMinutes() < 1) {
            throw new ValidationException("INVALID_BALANCE_SETTINGS", "Intervals and forecast days must be positive.");
        }
        BalanceSettingsView view = new BalanceSettingsView(command.monitoringEnabled(),
                command.defaultQueryIntervalMinutes(), command.defaultForecastDays(),
                command.defaultRepeatIntervalMinutes(), command.notificationsEnabled(), currency);
        try {
            String value = objectMapper.writeValueAsString(view);
            ModelSettingEntity setting = settingRepository.findBySettingKey(SETTINGS_KEY).orElseGet(() -> {
                ModelSettingEntity created = new ModelSettingEntity();
                created.setSettingKey(SETTINGS_KEY);
                return created;
            });
            setting.setSettingValue(value);
            setting.setUpdatedAt(clock.instant());
            settingRepository.save(setting);
        } catch (JacksonException exception) {
            throw new ValidationException("INVALID_BALANCE_SETTINGS", "Balance settings cannot be serialized.");
        }
        return view;
    }

    @Transactional(readOnly = true)
    public List<BalanceProviderView> listProviders() {
        return providerRepository.findAll().stream()
                .map(provider -> toProviderView(provider, configRepository.findByProviderId(provider.getId()).orElse(null)))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<BalanceChannelView> channelCapabilities() {
        return List.of(
                new BalanceChannelView("EMAIL", true, "LOCAL_SIMULATED"),
                new BalanceChannelView("SMS", true, "LOCAL_SIMULATED"),
                new BalanceChannelView("WEBHOOK", true, "LOCAL_SIMULATED"));
    }

    @Transactional
    public BalanceProviderView saveProviderConfig(long providerId, SaveBalanceConfigCommand command) {
        ModelProviderEntity provider = requireProvider(providerId);
        ModelBalanceConfigEntity config = configRepository.findByProviderId(providerId).orElse(null);
        boolean creating = config == null;
        if (creating) {
            config = new ModelBalanceConfigEntity();
            config.setProviderId(providerId);
            config.setEnabled(false);
            config.setApiEnabled(false);
            config.setNotificationEnabled(true);
            config.setSimulatedEnabled(false);
            config.setErrorRuleEnabled(false);
            config.setForecastEnabled(false);
            config.setCurrency("CNY");
            config.setWarningThreshold(new BigDecimal("100"));
            config.setCriticalThreshold(new BigDecimal("20"));
            config.setRecoveryThreshold(new BigDecimal("120"));
            config.setForecastDays(3);
            config.setRepeatIntervalMinutes(360);
            config.setQueryIntervalMinutes(10);
            config.setConfirmCount(2);
            config.setCurrentStatus("NORMAL");
            config.setConsecutiveLow(0);
            config.setCreatedAt(clock.instant());
        }
        if (command.enabled() != null) config.setEnabled(command.enabled());
        if (command.apiEnabled() != null) config.setApiEnabled(command.apiEnabled());
        if (command.notificationEnabled() != null) config.setNotificationEnabled(command.notificationEnabled());
        if (command.simulatedEnabled() != null) config.setSimulatedEnabled(command.simulatedEnabled());
        if (command.errorRuleEnabled() != null) config.setErrorRuleEnabled(command.errorRuleEnabled());
        if (command.forecastEnabled() != null) config.setForecastEnabled(command.forecastEnabled());
        if (StringUtils.hasText(command.currency())) config.setCurrency(command.currency().trim().toUpperCase());
        if (command.warningThreshold() != null) config.setWarningThreshold(command.warningThreshold());
        if (command.criticalThreshold() != null) config.setCriticalThreshold(command.criticalThreshold());
        if (command.recoveryThreshold() != null) config.setRecoveryThreshold(command.recoveryThreshold());
        if (command.forecastDays() != null) config.setForecastDays(command.forecastDays());
        if (command.repeatIntervalMinutes() != null) config.setRepeatIntervalMinutes(command.repeatIntervalMinutes());
        if (command.queryIntervalMinutes() != null) config.setQueryIntervalMinutes(command.queryIntervalMinutes());
        if (command.confirmCount() != null) config.setConfirmCount(command.confirmCount());
        if (command.currentBalance() != null) config.setCurrentBalance(command.currentBalance());
        if (command.simulatedBalance() != null) config.setSimulatedBalance(command.simulatedBalance());
        config.setUpdatedBy(currentUsername());
        config.setUpdatedAt(clock.instant());
        return toProviderView(provider, configRepository.save(config));
    }

    @Transactional
    public BalanceProviderView setProviderNotifications(long providerId, boolean enabled) {
        ModelProviderEntity provider = requireProvider(providerId);
        ModelBalanceConfigEntity config = requireConfig(providerId);
        config.setNotificationEnabled(enabled);
        config.setUpdatedAt(clock.instant());
        return toProviderView(provider, configRepository.save(config));
    }

    @Transactional
    public BalanceProviderView resumeOfficial(long providerId) {
        ModelProviderEntity provider = requireProvider(providerId);
        ModelBalanceConfigEntity config = requireConfig(providerId);
        config.setLastError(null);
        config.setSilenceUntil(null);
        config.setConsecutiveLow(0);
        config.setCurrentStatus("NORMAL");
        config.setUpdatedAt(clock.instant());
        return toProviderView(provider, configRepository.save(config));
    }

    @Transactional
    public BalanceSnapshotView checkProvider(long providerId) {
        requireProvider(providerId);
        ModelBalanceConfigEntity config = configRepository.findByProviderId(providerId)
                .orElseThrow(() -> new ConflictException("BALANCE_CONFIG_NOT_FOUND", "Configure balance monitoring for this provider first."));
        Instant now = clock.instant();
        BigDecimal balance = config.isSimulatedEnabled() ? config.getSimulatedBalance() : config.getCurrentBalance();
        ModelBalanceSnapshotEntity snapshot = new ModelBalanceSnapshotEntity();
        snapshot.setProviderId(providerId);
        snapshot.setSourceType(config.isSimulatedEnabled() ? "SIMULATED" : "API");
        snapshot.setCurrency(config.getCurrency());
        snapshot.setCheckedAt(now);
        snapshot.setCreatedAt(now);
        snapshot.setBalance(balance);
        if (balance == null) {
            snapshot.setStatus("ERROR");
            snapshot.setErrorMessage("No balance is available for manual checking.");
            config.setLastCheckTime(now);
            config.setLastError(snapshot.getErrorMessage());
            config.setUpdatedAt(now);
            snapshotRepository.save(snapshot);
            configRepository.save(config);
            return toSnapshotView(snapshot);
        }
        String status = "NORMAL";
        if (balance.compareTo(config.getCriticalThreshold()) <= 0) {
            status = "CRITICAL";
        } else if (balance.compareTo(config.getWarningThreshold()) <= 0) {
            status = "WARNING";
        }
        snapshot.setStatus(status);
        snapshot.setPrecisionType("EXACT");
        config.setCurrentBalance(balance);
        config.setCurrentStatus(status);
        config.setLastCheckTime(now);
        config.setLastSuccessTime(now);
        config.setLastError(null);
        if ("NORMAL".equals(status)) {
            config.setConsecutiveLow(0);
            incidentRepository.findFirstByProviderIdAndStatusInOrderByIdDesc(providerId,
                    List.of("OPEN", "ACKED")).ifPresent(incident -> {
                        incident.setStatus("RESOLVED");
                        incident.setResolvedAt(now);
                        incident.setUpdatedAt(now);
                        incidentRepository.save(incident);
                    });
        } else {
            config.setConsecutiveLow(config.getConsecutiveLow() + 1);
            if (config.getConsecutiveLow() >= Math.max(1, config.getConfirmCount())) {
                ModelBalanceIncidentEntity incident = incidentRepository
                        .findFirstByProviderIdAndStatusInOrderByIdDesc(providerId, List.of("OPEN", "ACKED"))
                        .orElseGet(() -> {
                            ModelBalanceIncidentEntity created = new ModelBalanceIncidentEntity();
                            created.setProviderId(providerId);
                            created.setStatus("OPEN");
                            created.setOpenedAt(now);
                            created.setCreatedAt(now);
                            return created;
                        });
                incident.setSeverity(status);
                incident.setTriggerSource(snapshot.getSourceType());
                incident.setBalance(balance);
                incident.setThresholdAmount("CRITICAL".equals(status)
                        ? config.getCriticalThreshold() : config.getWarningThreshold());
                incident.setCurrency(config.getCurrency());
                incident.setReason("Provider balance " + status.toLowerCase() + " threshold reached.");
                incident.setLastTriggeredAt(now);
                incident.setUpdatedAt(now);
                incidentRepository.save(incident);
                notifyRecipients(incident, providerId, now);
            }
        }
        config.setUpdatedAt(now);
        snapshotRepository.save(snapshot);
        configRepository.save(config);
        return toSnapshotView(snapshot);
    }

    @Transactional(readOnly = true)
    public PageResult<BalanceSnapshotView> listSnapshots(long providerId, int page, int size) {
        requireProvider(providerId);
        PageRequest pageRequest = ModelPaging.of(page, size);
        Page<ModelBalanceSnapshotEntity> result = snapshotRepository
                .findByProviderIdOrderByCheckedAtDescIdDesc(providerId, pageRequest);
        return new PageResult<>(result.stream().map(ProviderBalanceService::toSnapshotView).toList(),
                page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public PageResult<RecipientView> listRecipients(int page, int size) {
        PageRequest pageRequest = ModelPaging.of(page, size);
        Page<ModelBalanceRecipientEntity> result = recipientRepository.findAllByOrderByIdAsc(pageRequest);
        return new PageResult<>(result.stream().map(ProviderBalanceService::toRecipientView).toList(),
                page, size, result.getTotalElements());
    }

    @Transactional
    public RecipientView saveRecipient(SaveRecipientCommand command) {
        String channel = requireChannel(command.channel());
        String target = requireText(command.targetValue(), "INVALID_RECIPIENT_TARGET", "targetValue is required.");
        String hash = sha256(channel + ":" + target);
        ModelBalanceRecipientEntity entity = command.id() == null ? null
                : recipientRepository.findById(command.id())
                        .orElseThrow(() -> new NotFoundException("BALANCE_RECIPIENT_NOT_FOUND", "Balance recipient was not found."));
        if (entity == null) {
            if (recipientRepository.findByChannelAndTargetHash(channel, hash).isPresent()) {
                throw new ConflictException("BALANCE_RECIPIENT_CONFLICT", "This recipient already exists for the channel.");
            }
            entity = new ModelBalanceRecipientEntity();
            entity.setCreatedAt(clock.instant());
        } else {
            long entityId = entity.getId();
            recipientRepository.findByChannelAndTargetHash(channel, hash).filter(other -> !other.getId().equals(entityId))
                    .ifPresent(other -> {
                        throw new ConflictException("BALANCE_RECIPIENT_CONFLICT", "This recipient already exists for the channel.");
                    });
        }
        entity.setRecipientName(requireText(command.recipientName(), "INVALID_RECIPIENT_NAME", "recipientName is required."));
        entity.setChannel(channel);
        entity.setTargetValue(target);
        entity.setTargetHash(hash);
        entity.setDisplayValue(maskTarget(channel, target));
        entity.setEnabled(command.enabled() == null || command.enabled());
        entity.setDailyReportEnabled(Boolean.TRUE.equals(command.dailyReportEnabled()));
        entity.setProviderIds(joinProviderIds(command.providerIds()));
        entity.setUpdatedAt(clock.instant());
        return toRecipientView(recipientRepository.save(entity));
    }

    @Transactional
    public void deleteRecipients(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new ValidationException("INVALID_RECIPIENT_IDS", "recipient ids must not be empty.");
        }
        for (Long id : ids) {
            ModelBalanceRecipientEntity entity = recipientRepository.findById(id)
                    .orElseThrow(() -> new NotFoundException("BALANCE_RECIPIENT_NOT_FOUND", "Balance recipient was not found."));
            recipientRepository.delete(entity);
        }
    }

    @Transactional
    public DeliveryView testRecipient(long recipientId) {
        ModelBalanceRecipientEntity recipient = recipientRepository.findById(recipientId)
                .orElseThrow(() -> new NotFoundException("BALANCE_RECIPIENT_NOT_FOUND", "Balance recipient was not found."));
        Instant now = clock.instant();
        ModelBalanceDeliveryEntity delivery = new ModelBalanceDeliveryEntity();
        delivery.setRecipientId(recipientId);
        delivery.setChannel(recipient.getChannel());
        delivery.setDeliveryType("TEST");
        delivery.setStatus("SUCCESS");
        delivery.setMessageId("local-" + UUID.randomUUID().toString().replace("-", ""));
        delivery.setAttemptedAt(now);
        delivery.setSucceededAt(now);
        delivery.setCreatedAt(now);
        return toDeliveryView(deliveryRepository.save(delivery));
    }

    @Transactional(readOnly = true)
    public PageResult<IncidentView> listIncidents(Long providerId, String status, int page, int size) {
        PageRequest pageRequest = ModelPaging.of(page, size);
        Specification<ModelBalanceIncidentEntity> spec = (root, query, cb) -> cb.conjunction();
        if (providerId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("providerId"), providerId));
        }
        if (StringUtils.hasText(status)) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status.trim().toUpperCase()));
        }
        Page<ModelBalanceIncidentEntity> result = incidentRepository.findAll(spec, pageRequest);
        return new PageResult<>(result.stream().sorted((a, b) -> Long.compare(b.getId(), a.getId()))
                .map(ProviderBalanceService::toIncidentView).toList(), page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public PageResult<DeliveryView> listDeliveries(Long incidentId, String status, int page, int size) {
        PageRequest pageRequest = ModelPaging.of(page, size);
        Specification<ModelBalanceDeliveryEntity> spec = (root, query, cb) -> cb.conjunction();
        if (incidentId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("incidentId"), incidentId));
        }
        if (StringUtils.hasText(status)) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status.trim().toUpperCase()));
        }
        Page<ModelBalanceDeliveryEntity> result = deliveryRepository.findAll(spec, pageRequest);
        return new PageResult<>(result.stream().map(ProviderBalanceService::toDeliveryView).toList(),
                page, size, result.getTotalElements());
    }

    @Transactional
    public IncidentView acknowledge(long incidentId, Integer silenceMinutes) {
        ModelBalanceIncidentEntity incident = incidentRepository.findById(incidentId)
                .orElseThrow(() -> new NotFoundException("BALANCE_INCIDENT_NOT_FOUND", "Balance incident was not found."));
        if ("RESOLVED".equals(incident.getStatus())) {
            throw new ConflictException("BALANCE_INCIDENT_RESOLVED", "The balance incident is already resolved.");
        }
        Instant now = clock.instant();
        incident.setStatus("ACKED");
        incident.setAcknowledgedAt(now);
        incident.setAcknowledgedBy(currentUsername());
        incident.setUpdatedAt(now);
        if (silenceMinutes != null && silenceMinutes > 0) {
            configRepository.findByProviderId(incident.getProviderId()).ifPresent(config -> {
                config.setSilenceUntil(now.plus(Duration.ofMinutes(silenceMinutes)));
                config.setUpdatedAt(now);
                configRepository.save(config);
            });
        }
        return toIncidentView(incidentRepository.save(incident));
    }

    @Transactional(readOnly = true)
    public PageResult<ErrorRuleView> listBalanceRules(String providerCode, int page, int size) {
        return errorRuleService.listRules(providerCode, null, BALANCE_ERROR_CODE, null, page, size);
    }

    @Transactional
    public ErrorRuleView createBalanceRule(SaveErrorRuleCommand command) {
        return errorRuleService.createRule(forceBalanceCode(command));
    }

    @Transactional
    public ErrorRuleView updateBalanceRule(long ruleId, SaveErrorRuleCommand command) {
        assertBalanceRule(ruleId);
        return errorRuleService.updateRule(ruleId, forceBalanceCode(command));
    }

    @Transactional
    public ErrorRuleView toggleBalanceRule(long ruleId, boolean enabled) {
        assertBalanceRule(ruleId);
        return errorRuleService.toggleRule(ruleId, enabled);
    }

    @Transactional
    public void deleteBalanceRule(long ruleId) {
        assertBalanceRule(ruleId);
        errorRuleService.deleteRule(ruleId);
    }

    private void assertBalanceRule(long ruleId) {
        ErrorRuleView rule = errorRuleService.getRule(ruleId);
        if (!BALANCE_ERROR_CODE.equals(rule.errorCode())) {
            throw new NotFoundException("BALANCE_RULE_NOT_FOUND", "Balance rule was not found.");
        }
    }

    private static SaveErrorRuleCommand forceBalanceCode(SaveErrorRuleCommand command) {
        return new SaveErrorRuleCommand(command.providerCode(), command.modelCode(), command.ruleName(),
                command.matchType(), command.matchPattern(), command.matchField(), command.caseSensitive(),
                BALANCE_ERROR_CODE, command.userMessage(), command.priority(), command.enabled(), command.remark());
    }

    private void notifyRecipients(ModelBalanceIncidentEntity incident, long providerId, Instant now) {
        for (ModelBalanceRecipientEntity recipient : recipientRepository.findAllByEnabledTrueOrderByIdAsc()) {
            if (!recipientApplies(recipient, providerId)) {
                continue;
            }
            ModelBalanceDeliveryEntity delivery = new ModelBalanceDeliveryEntity();
            delivery.setIncidentId(incident.getId());
            delivery.setProviderId(providerId);
            delivery.setRecipientId(recipient.getId());
            delivery.setChannel(recipient.getChannel());
            delivery.setDeliveryType("ALERT");
            delivery.setStatus("SUCCESS");
            delivery.setMessageId("local-" + UUID.randomUUID().toString().replace("-", ""));
            delivery.setAttemptedAt(now);
            delivery.setSucceededAt(now);
            delivery.setCreatedAt(now);
            deliveryRepository.save(delivery);
        }
    }

    private static boolean recipientApplies(ModelBalanceRecipientEntity recipient, long providerId) {
        if (!StringUtils.hasText(recipient.getProviderIds())) {
            return true;
        }
        for (String value : recipient.getProviderIds().split(",")) {
            if (value.trim().equals(String.valueOf(providerId))) {
                return true;
            }
        }
        return false;
    }

    private ModelProviderEntity requireProvider(long providerId) {
        return providerRepository.findById(providerId)
                .orElseThrow(() -> new NotFoundException("MODEL_PROVIDER_NOT_FOUND", "Model provider was not found."));
    }

    private ModelBalanceConfigEntity requireConfig(long providerId) {
        return configRepository.findByProviderId(providerId)
                .orElseThrow(() -> new NotFoundException("BALANCE_CONFIG_NOT_FOUND", "Balance monitoring is not configured for this provider."));
    }

    private String currentUsername() {
        return identityService.currentPrincipal().username();
    }

    private static String requireChannel(String channel) {
        String normalized = StringUtils.hasText(channel) ? channel.trim().toUpperCase() : "";
        if (!RECIPIENT_CHANNELS.contains(normalized)) {
            throw new ValidationException("INVALID_RECIPIENT_CHANNEL", "Unsupported notification channel.");
        }
        return normalized;
    }

    private static String requireText(String value, String code, String message) {
        if (!StringUtils.hasText(value)) {
            throw new ValidationException(code, message);
        }
        return value.trim();
    }

    private static String joinProviderIds(List<Long> providerIds) {
        if (providerIds == null || providerIds.isEmpty()) return null;
        List<String> values = new ArrayList<>();
        for (Long id : providerIds) {
            if (id == null || id <= 0) {
                throw new ValidationException("INVALID_PROVIDER_ID", "providerIds must contain positive ids.");
            }
            values.add(String.valueOf(id));
        }
        return String.join(",", values);
    }

    private static List<Long> parseProviderIds(String csv) {
        if (!StringUtils.hasText(csv)) return List.of();
        List<Long> values = new ArrayList<>();
        for (String value : csv.split(",")) {
            if (StringUtils.hasText(value)) values.add(Long.parseLong(value.trim()));
        }
        return values;
    }

    private static String maskTarget(String channel, String target) {
        if ("EMAIL".equals(channel)) {
            int at = target.indexOf('@');
            if (at > 0) return target.charAt(0) + "***" + target.substring(at);
        }
        if (target.length() <= 4) return "****";
        return target.substring(0, 2) + "****" + target.substring(target.length() - 2);
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }

    private static BalanceSettingsView defaultSettings() {
        return new BalanceSettingsView(true, 10, 3, 360, true, "CNY");
    }

    private BalanceProviderView toProviderView(ModelProviderEntity provider, ModelBalanceConfigEntity config) {
        if (config == null) {
            return new BalanceProviderView(provider.getId(), provider.getCode(), provider.getDisplayName(), false,
                    false, false, false, false, false, false, "CNY", null, null, null, 3, 360, 10, 2,
                    "NOT_CONFIGURED", null, null, null, null, null, null, 0);
        }
        return new BalanceProviderView(provider.getId(), provider.getCode(), provider.getDisplayName(), true,
                config.isEnabled(), config.isApiEnabled(), config.isNotificationEnabled(),
                config.isSimulatedEnabled(), config.isErrorRuleEnabled(), config.isForecastEnabled(),
                config.getCurrency(), config.getWarningThreshold(), config.getCriticalThreshold(),
                config.getRecoveryThreshold(), config.getForecastDays(), config.getRepeatIntervalMinutes(),
                config.getQueryIntervalMinutes(), config.getConfirmCount(), config.getCurrentStatus(),
                config.getCurrentBalance(), config.getSimulatedBalance(), config.getLastCheckTime(),
                config.getLastSuccessTime(), config.getLastError(), config.getSilenceUntil(),
                config.getConsecutiveLow());
    }

    private static BalanceSnapshotView toSnapshotView(ModelBalanceSnapshotEntity entity) {
        return new BalanceSnapshotView(entity.getId(), entity.getProviderId(), entity.getSourceType(),
                entity.getBalance(), entity.getCurrency(), entity.getStatus(), entity.getPrecisionType(),
                entity.getDetailJson(), entity.getErrorMessage(), entity.getCheckedAt());
    }

    private static RecipientView toRecipientView(ModelBalanceRecipientEntity entity) {
        return new RecipientView(entity.getId(), entity.getRecipientName(), entity.getChannel(),
                entity.getDisplayValue(), entity.isEnabled(), entity.isDailyReportEnabled(),
                parseProviderIds(entity.getProviderIds()), entity.getCreatedAt(), entity.getUpdatedAt());
    }

    private static IncidentView toIncidentView(ModelBalanceIncidentEntity entity) {
        return new IncidentView(entity.getId(), entity.getProviderId(), entity.getSeverity(), entity.getStatus(),
                entity.getTriggerSource(), entity.getBalance(), entity.getThresholdAmount(), entity.getCurrency(),
                entity.getReason(), entity.getOpenedAt(), entity.getLastTriggeredAt(), entity.getNextNotifyAt(),
                entity.getAcknowledgedAt(), entity.getAcknowledgedBy(), entity.getResolvedAt());
    }

    private static DeliveryView toDeliveryView(ModelBalanceDeliveryEntity entity) {
        return new DeliveryView(entity.getId(), entity.getIncidentId(), entity.getProviderId(),
                entity.getRecipientId(), entity.getChannel(), entity.getDeliveryType(), entity.getStatus(),
                entity.getMessageId(), entity.getErrorMessage(), entity.getAttemptedAt(), entity.getSucceededAt());
    }

    public record BalanceSettingsView(boolean monitoringEnabled, int defaultQueryIntervalMinutes,
                                      int defaultForecastDays, int defaultRepeatIntervalMinutes,
                                      boolean notificationsEnabled, String defaultCurrency) {
    }

    public record BalanceProviderView(long providerId, String code, String displayName, boolean configured,
                                      boolean enabled, boolean apiEnabled, boolean notificationEnabled,
                                      boolean simulatedEnabled, boolean errorRuleEnabled, boolean forecastEnabled,
                                      String currency, BigDecimal warningThreshold, BigDecimal criticalThreshold,
                                      BigDecimal recoveryThreshold, int forecastDays, int repeatIntervalMinutes,
                                      int queryIntervalMinutes, int confirmCount, String currentStatus,
                                      BigDecimal currentBalance, BigDecimal simulatedBalance, Instant lastCheckTime,
                                      Instant lastSuccessTime, String lastError, Instant silenceUntil,
                                      int consecutiveLow) {
    }

    public record BalanceChannelView(String channel, boolean available, String mode) {
    }

    public record BalanceSnapshotView(long id, long providerId, String sourceType, BigDecimal balance,
                                      String currency, String status, String precisionType, String detailJson,
                                      String errorMessage, Instant checkedAt) {
    }

    public record RecipientView(long id, String recipientName, String channel, String displayValue,
                                boolean enabled, boolean dailyReportEnabled, List<Long> providerIds,
                                Instant createdAt, Instant updatedAt) {
    }

    public record IncidentView(long id, long providerId, String severity, String status, String triggerSource,
                               BigDecimal balance, BigDecimal thresholdAmount, String currency, String reason,
                               Instant openedAt, Instant lastTriggeredAt, Instant nextNotifyAt,
                               Instant acknowledgedAt, String acknowledgedBy, Instant resolvedAt) {
    }

    public record DeliveryView(long id, Long incidentId, Long providerId, long recipientId, String channel,
                               String deliveryType, String status, String messageId, String errorMessage,
                               Instant attemptedAt, Instant succeededAt) {
    }

    public record BalanceSettingsCommand(boolean monitoringEnabled, int defaultQueryIntervalMinutes,
                                         int defaultForecastDays, int defaultRepeatIntervalMinutes,
                                         boolean notificationsEnabled, String defaultCurrency) {
    }

    public record SaveBalanceConfigCommand(Boolean enabled, Boolean apiEnabled, Boolean notificationEnabled,
                                           Boolean simulatedEnabled, Boolean errorRuleEnabled,
                                           Boolean forecastEnabled, String currency, BigDecimal warningThreshold,
                                           BigDecimal criticalThreshold, BigDecimal recoveryThreshold,
                                           Integer forecastDays, Integer repeatIntervalMinutes,
                                           Integer queryIntervalMinutes, Integer confirmCount,
                                           BigDecimal currentBalance, BigDecimal simulatedBalance) {
    }

    public record SaveRecipientCommand(Long id, String recipientName, String channel, String targetValue,
                                       Boolean enabled, Boolean dailyReportEnabled, List<Long> providerIds) {
    }
}
