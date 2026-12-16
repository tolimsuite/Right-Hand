package com.righthand.model.service;

import com.righthand.communal.page.PageResult;
import com.righthand.model.infrastructure.persistence.ModelErrorRuleEntity;
import com.righthand.model.infrastructure.persistence.ModelErrorRuleRepository;
import com.righthand.model.infrastructure.persistence.ModelSettingEntity;
import com.righthand.model.infrastructure.persistence.ModelSettingRepository;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class ModelErrorRuleService {
    private static final String CACHE_STATE_KEY = "error-rule.cache.state";
    private static final Set<String> MATCH_TYPES = Set.of("HTTP_STATUS", "CODE", "KEYWORD", "REGEX", "JSON_PATH");

    private final ModelErrorRuleRepository ruleRepository;
    private final ModelSettingRepository settingRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public ModelErrorRuleService(
            ModelErrorRuleRepository ruleRepository,
            ModelSettingRepository settingRepository,
            ObjectMapper objectMapper,
            Clock clock) {
        this.ruleRepository = ruleRepository;
        this.settingRepository = settingRepository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResult<ErrorRuleView> listRules(
            String providerCode, String modelCode, String errorCode, Boolean enabled, int page, int size) {
        PageRequest pageRequest = ModelPaging.of(page, size);
        Specification<ModelErrorRuleEntity> spec = (root, query, cb) -> cb.conjunction();
        if (StringUtils.hasText(providerCode)) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("providerCode"), providerCode.trim()));
        }
        if (StringUtils.hasText(modelCode)) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("modelCode"), modelCode.trim()));
        }
        if (StringUtils.hasText(errorCode)) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("errorCode"), errorCode.trim()));
        }
        if (enabled != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("enabled"), enabled));
        }
        spec = spec.and((root, query, cb) -> {
            query.orderBy(cb.asc(root.get("priority")), cb.asc(root.get("id")));
            return cb.conjunction();
        });
        Page<ModelErrorRuleEntity> result = ruleRepository.findAll(spec, pageRequest);
        return new PageResult<>(result.stream().map(ModelErrorRuleService::toView).toList(), page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public ErrorRuleView getRule(long ruleId) {
        return toView(requireRule(ruleId));
    }

    @Transactional
    public ErrorRuleView createRule(SaveErrorRuleCommand command) {
        Instant now = clock.instant();
        ModelErrorRuleEntity entity = new ModelErrorRuleEntity();
        apply(entity, command, now);
        entity.setBuiltin(false);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        return toView(ruleRepository.save(entity));
    }

    @Transactional
    public ErrorRuleView updateRule(long ruleId, SaveErrorRuleCommand command) {
        ModelErrorRuleEntity entity = requireRule(ruleId);
        apply(entity, command, clock.instant());
        entity.setUpdatedAt(clock.instant());
        return toView(ruleRepository.save(entity));
    }

    @Transactional
    public void deleteRule(long ruleId) {
        ModelErrorRuleEntity entity = requireRule(ruleId);
        if (entity.isBuiltin()) {
            throw new ConflictException("ERROR_RULE_BUILTIN_IMMUTABLE", "Built-in error rules cannot be deleted.");
        }
        ruleRepository.delete(entity);
    }

    @Transactional
    public ErrorRuleView toggleRule(long ruleId, boolean enabled) {
        ModelErrorRuleEntity entity = requireRule(ruleId);
        entity.setEnabled(enabled);
        entity.setUpdatedAt(clock.instant());
        return toView(ruleRepository.save(entity));
    }

    @Transactional(readOnly = true)
    public ErrorRuleTestView testRule(TestRuleCommand command) {
        int httpStatus = command.httpStatus() == null ? -1 : command.httpStatus();
        String raw = command.rawMessage() == null ? "" : command.rawMessage();
        for (ModelErrorRuleEntity rule : ruleRepository.findByEnabledTrueOrderByPriorityAscIdAsc()) {
            if (StringUtils.hasText(rule.getProviderCode()) && !rule.getProviderCode().equals(command.providerCode())) {
                continue;
            }
            if (StringUtils.hasText(rule.getModelCode()) && !rule.getModelCode().equals(command.modelCode())) {
                continue;
            }
            if (matches(rule, httpStatus, raw)) {
                ErrorCodeOption option = errorCodeOption(rule.getErrorCode());
                return new ErrorRuleTestView(true, rule.getId(), rule.getRuleName(), rule.getErrorCode(),
                        StringUtils.hasText(rule.getUserMessage()) ? rule.getUserMessage() : option.userMessage(),
                        option.retryable(), option.needRecharge(), option.errorType());
            }
        }
        ErrorCodeOption unknown = errorCodeOption("UPSTREAM_UNKNOWN");
        return new ErrorRuleTestView(false, null, null, unknown.code(), unknown.userMessage(),
                unknown.retryable(), unknown.needRecharge(), unknown.errorType());
    }

    @Transactional
    public ErrorRuleCacheView rebuildCache() {
        Instant now = clock.instant();
        long ruleCount = ruleRepository.count();
        String value = "{\"rebuiltAt\":\"" + now + "\",\"ruleCount\":" + ruleCount + "}";
        ModelSettingEntity setting = settingRepository.findBySettingKey(CACHE_STATE_KEY).orElseGet(() -> {
            ModelSettingEntity created = new ModelSettingEntity();
            created.setSettingKey(CACHE_STATE_KEY);
            return created;
        });
        setting.setSettingValue(value);
        setting.setUpdatedAt(now);
        settingRepository.save(setting);
        return new ErrorRuleCacheView(now, ruleCount, true);
    }

    public List<ErrorCodeOption> errorCodes() {
        return List.of(
                new ErrorCodeOption("PROVIDER_BALANCE_INSUFFICIENT", "BILLING", "PROVIDER",
                        "Provider balance is insufficient. Recharge the provider account.", false, true),
                new ErrorCodeOption("PROVIDER_AUTH_FAILED", "AUTH", "PROVIDER",
                        "Provider authentication failed.", false, false),
                new ErrorCodeOption("PROVIDER_RATE_LIMITED", "RATE_LIMIT", "PROVIDER",
                        "Provider rate limit exceeded. Try again later.", true, false),
                new ErrorCodeOption("PROVIDER_TIMEOUT", "TIMEOUT", "PROVIDER",
                        "Provider request timed out.", true, false),
                new ErrorCodeOption("PROVIDER_SERVER_ERROR", "SERVER", "PROVIDER",
                        "Provider returned a server error.", true, false),
                new ErrorCodeOption("CONTENT_REJECTED", "CONTENT", "PROVIDER",
                        "Content was rejected by the provider.", false, false),
                new ErrorCodeOption("UPSTREAM_UNKNOWN", "UNKNOWN", "PROVIDER",
                        "The upstream request failed.", false, false));
    }

    private void apply(ModelErrorRuleEntity entity, SaveErrorRuleCommand command, Instant now) {
        String ruleName = requireText(command.ruleName(), "INVALID_RULE_NAME", "ruleName is required.");
        String matchType = requireText(command.matchType(), "INVALID_MATCH_TYPE", "matchType is required.").toUpperCase();
        if (!MATCH_TYPES.contains(matchType)) {
            throw new ValidationException("INVALID_MATCH_TYPE", "Unsupported matchType: " + matchType);
        }
        String matchPattern = requireText(command.matchPattern(), "INVALID_MATCH_PATTERN", "matchPattern is required.");
        if ("REGEX".equals(matchType)) {
            try {
                Pattern.compile(matchPattern);
            } catch (PatternSyntaxException exception) {
                throw new ValidationException("INVALID_MATCH_PATTERN", "The regular expression is invalid.");
            }
        }
        String errorCode = requireText(command.errorCode(), "INVALID_ERROR_CODE", "errorCode is required.");
        entity.setProviderCode(normalize(command.providerCode()));
        entity.setModelCode(normalize(command.modelCode()));
        entity.setRuleName(ruleName);
        entity.setMatchType(matchType);
        entity.setMatchPattern(matchPattern);
        entity.setMatchField(normalize(command.matchField()));
        entity.setCaseSensitive(Boolean.TRUE.equals(command.caseSensitive()));
        entity.setErrorCode(errorCode);
        entity.setUserMessage(normalize(command.userMessage()));
        entity.setPriority(command.priority() == null ? 100 : command.priority());
        entity.setEnabled(command.enabled() == null || command.enabled());
        entity.setRemark(normalize(command.remark()));
    }

    private boolean matches(ModelErrorRuleEntity rule, int httpStatus, String raw) {
        String matchType = rule.getMatchType();
        String pattern = rule.getMatchPattern();
        boolean caseSensitive = rule.isCaseSensitive();
        if ("HTTP_STATUS".equals(matchType)) {
            if (httpStatus < 0) return false;
            for (String token : pattern.split(",")) {
                token = token.trim();
                if (token.contains("-")) {
                    String[] range = token.split("-");
                    try {
                        int from = Integer.parseInt(range[0].trim());
                        int to = Integer.parseInt(range[1].trim());
                        if (httpStatus >= from && httpStatus <= to) return true;
                    } catch (NumberFormatException ignored) {
                        continue;
                    }
                } else {
                    try {
                        if (httpStatus == Integer.parseInt(token)) return true;
                    } catch (NumberFormatException ignored) {
                        continue;
                    }
                }
            }
            return false;
        }
        if ("CODE".equals(matchType) || "KEYWORD".equals(matchType)) {
            String haystack = caseSensitive ? raw : raw.toLowerCase();
            for (String token : pattern.split(",")) {
                String needle = caseSensitive ? token.trim() : token.trim().toLowerCase();
                if (!needle.isEmpty() && haystack.contains(needle)) return true;
            }
            return false;
        }
        if ("REGEX".equals(matchType)) {
            try {
                int flags = caseSensitive ? 0 : Pattern.CASE_INSENSITIVE;
                return Pattern.compile(pattern, flags).matcher(raw).find();
            } catch (PatternSyntaxException exception) {
                return false;
            }
        }
        if ("JSON_PATH".equals(matchType)) {
            try {
                JsonNode root = objectMapper.readTree(raw);
                JsonNode node = navigate(root, rule.getMatchField());
                if (node == null) return false;
                String value = node.asString();
                String haystack = caseSensitive ? value : value.toLowerCase();
                for (String token : pattern.split(",")) {
                    String needle = caseSensitive ? token.trim() : token.trim().toLowerCase();
                    if (!needle.isEmpty() && haystack.contains(needle)) return true;
                }
            } catch (JacksonException exception) {
                return false;
            }
        }
        return false;
    }

    private static JsonNode navigate(JsonNode root, String field) {
        if (root == null || !StringUtils.hasText(field)) return null;
        String path = field.trim();
        if (path.startsWith("$")) path = path.substring(1);
        if (path.startsWith(".")) path = path.substring(1);
        JsonNode current = root;
        for (String segment : path.split("\\.")) {
            if (current == null) return null;
            current = current.get(segment);
        }
        return current;
    }

    private ModelErrorRuleEntity requireRule(long ruleId) {
        return ruleRepository.findById(ruleId)
                .orElseThrow(() -> new NotFoundException("ERROR_RULE_NOT_FOUND", "Provider error rule was not found."));
    }

    private static ErrorCodeOption errorCodeOption(String code) {
        return switch (code) {
            case "PROVIDER_BALANCE_INSUFFICIENT" -> new ErrorCodeOption(code, "BILLING", "PROVIDER",
                    "Provider balance is insufficient. Recharge the provider account.", false, true);
            case "PROVIDER_AUTH_FAILED" -> new ErrorCodeOption(code, "AUTH", "PROVIDER",
                    "Provider authentication failed.", false, false);
            case "PROVIDER_RATE_LIMITED" -> new ErrorCodeOption(code, "RATE_LIMIT", "PROVIDER",
                    "Provider rate limit exceeded. Try again later.", true, false);
            case "PROVIDER_TIMEOUT" -> new ErrorCodeOption(code, "TIMEOUT", "PROVIDER",
                    "Provider request timed out.", true, false);
            case "PROVIDER_SERVER_ERROR" -> new ErrorCodeOption(code, "SERVER", "PROVIDER",
                    "Provider returned a server error.", true, false);
            case "CONTENT_REJECTED" -> new ErrorCodeOption(code, "CONTENT", "PROVIDER",
                    "Content was rejected by the provider.", false, false);
            default -> new ErrorCodeOption("UPSTREAM_UNKNOWN", "UNKNOWN", "PROVIDER",
                    "The upstream request failed.", false, false);
        };
    }

    private static String requireText(String value, String code, String message) {
        if (!StringUtils.hasText(value)) {
            throw new ValidationException(code, message);
        }
        return value.trim();
    }

    private static String normalize(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private static ErrorRuleView toView(ModelErrorRuleEntity entity) {
        return new ErrorRuleView(entity.getId(), entity.getProviderCode(), entity.getModelCode(),
                entity.getRuleName(), entity.getMatchType(), entity.getMatchPattern(), entity.getMatchField(),
                entity.isCaseSensitive(), entity.getErrorCode(), entity.getUserMessage(), entity.getPriority(),
                entity.isEnabled(), entity.isBuiltin(), entity.getRemark(), entity.getCreatedAt(), entity.getUpdatedAt());
    }

    public record ErrorRuleView(long id, String providerCode, String modelCode, String ruleName,
                                String matchType, String matchPattern, String matchField,
                                boolean caseSensitive, String errorCode, String userMessage, int priority,
                                boolean enabled, boolean builtin, String remark, Instant createdAt,
                                Instant updatedAt) {
    }

    public record ErrorRuleTestView(boolean matched, Long ruleId, String ruleName, String errorCode,
                                    String userMessage, boolean retryable, boolean needRecharge,
                                    String errorType) {
    }

    public record ErrorRuleCacheView(Instant rebuiltAt, long ruleCount, boolean rebuilt) {
    }

    public record ErrorCodeOption(String code, String errorType, String errorSource, String userMessage,
                                  boolean retryable, boolean needRecharge) {
    }

    public record SaveErrorRuleCommand(String providerCode, String modelCode, String ruleName,
                                       String matchType, String matchPattern, String matchField,
                                       Boolean caseSensitive, String errorCode, String userMessage,
                                       Integer priority, Boolean enabled, String remark) {
    }

    public record TestRuleCommand(String providerCode, String modelCode, Integer httpStatus,
                                  String rawMessage) {
    }
}
