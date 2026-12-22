package cn.tolim.righthand.application.core.common.error.rule;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandErrorLog;
import cn.tolim.righthand.application.core.platform.domain.RightHandProviderErrorRule;
import cn.tolim.righthand.application.core.platform.mapper.RightHandErrorLogMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ErrorLogRuleConversionService {

    private static final String GLOBAL_PROVIDER_PLACEHOLDER = "_global";
    private static final int DRAFT_PATTERN_MAX_CHARS = 80;

    private final RightHandErrorLogMapper errorLogMapper;
    private final ErrorRuleService errorRuleService;
    private final ErrorRuleEngine errorRuleEngine;

    public RightHandProviderErrorRule buildDraft(Long errorLogId) {
        RightHandErrorLog sample = getSample(errorLogId, false);
        ensureUnmatched(sample);

        String providerCode = normalizeProviderCode(sample.getProviderCode());
        RightHandProviderErrorRule draft = new RightHandProviderErrorRule();
        draft.setProviderCode(providerCode);
        draft.setModelCode(StrUtil.isBlank(sample.getModelCode()) ? null : sample.getModelCode());
        draft.setRuleName(StrUtil.isBlank(providerCode) ? "全局错误规则" : providerCode + " 错误规则");
        draft.setMatchType(ErrorRuleEngine.MATCH_KEYWORD);
        draft.setMatchPattern(buildDraftPattern(sample.getRawMessage()));
        draft.setCaseSensitive(0);
        draft.setErrorCode(null);
        draft.setPriority(100);
        draft.setEnabled(1);
        draft.setIsBuiltin(0);
        draft.setRemark("来源错误样本 #" + sample.getId());
        return draft;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long convert(Long errorLogId, RightHandProviderErrorRule rule, String operator) {
        RightHandErrorLog sample = getSample(errorLogId, true);
        ensureUnmatched(sample);
        if (Objects.isNull(rule)) {
            log.info(Messages.get(
                    "log.application_core.common.error.rule.error_log_rule_conversion_service.1", errorLogId));
            throw new ServiceException(
                    Messages.get("error.application_core.common.error.rule.error_log_rule_conversion_service.1"));
        }

        rule.setProviderCode(normalizeProviderCode(rule.getProviderCode()));
        if (StrUtil.isBlank(rule.getModelCode())) {
            rule.setModelCode(null);
        }
        if (Objects.isNull(rule.getEnabled())) {
            rule.setEnabled(1);
        }
        errorRuleService.validate(rule);
        if (Objects.equals(rule.getEnabled(), 0)) {
            log.info(Messages.get(
                    "log.application_core.common.error.rule.error_log_rule_conversion_service.2", errorLogId));
            throw new ServiceException(
                    Messages.get("error.application_core.common.error.rule.error_log_rule_conversion_service.2"));
        }
        ensureScopeMatches(sample, rule);

        int httpStatus = Objects.isNull(sample.getHttpStatus()) ? -1 : sample.getHttpStatus();
        if (!errorRuleEngine.matches(rule, httpStatus, sample.getRawMessage())) {
            log.info(Messages.get(
                    "log.application_core.common.error.rule.error_log_rule_conversion_service.3",
                    errorLogId,
                    rule.getMatchType()));
            throw new ServiceException(
                    Messages.get("error.application_core.common.error.rule.error_log_rule_conversion_service.3"));
        }

        Long ruleId = errorRuleService.add(rule, operator);
        RightHandErrorLog update = new RightHandErrorLog();
        update.setId(sample.getId());
        update.setMatchedRuleId(ruleId);
        update.setMatchedErrorCode(rule.getErrorCode());
        if (errorLogMapper.updateById(update) != 1) {
            log.error(Messages.get(
                    "log.application_core.common.error.rule.error_log_rule_conversion_service.4", errorLogId, ruleId));
            throw new ServiceException(
                    Messages.get("error.application_core.common.error.rule.error_log_rule_conversion_service.4"));
        }
        return ruleId;
    }

    private RightHandErrorLog getSample(Long errorLogId, boolean forUpdate) {
        if (Objects.isNull(errorLogId)) {
            log.info(Messages.get("log.application_core.common.error.rule.error_log_rule_conversion_service.5"));
            throw new ServiceException(
                    Messages.get("error.application_core.common.error.rule.error_log_rule_conversion_service.5"));
        }
        LambdaQueryWrapper<RightHandErrorLog> query = new LambdaQueryWrapper<RightHandErrorLog>()
                .select(
                        RightHandErrorLog::getId,
                        RightHandErrorLog::getProviderCode,
                        RightHandErrorLog::getModelCode,
                        RightHandErrorLog::getHttpStatus,
                        RightHandErrorLog::getRawMessage,
                        RightHandErrorLog::getMatchedRuleId)
                .eq(RightHandErrorLog::getId, errorLogId);
        if (forUpdate) {
            query.last("FOR UPDATE");
        }
        RightHandErrorLog sample =
                errorLogMapper.selectList(query).stream().findFirst().orElse(null);
        if (Objects.isNull(sample)) {
            log.info(Messages.get(
                    "log.application_core.common.error.rule.error_log_rule_conversion_service.6", errorLogId));
            throw new ServiceException(
                    Messages.get("error.application_core.common.error.rule.error_log_rule_conversion_service.6"));
        }
        return sample;
    }

    private void ensureUnmatched(RightHandErrorLog sample) {
        if (Objects.nonNull(sample.getMatchedRuleId())) {
            log.info(Messages.get(
                    "log.application_core.common.error.rule.error_log_rule_conversion_service.7",
                    sample.getId(),
                    sample.getMatchedRuleId()));
            throw new ServiceException(
                    Messages.get("error.application_core.common.error.rule.error_log_rule_conversion_service.7"));
        }
    }

    private void ensureScopeMatches(RightHandErrorLog sample, RightHandProviderErrorRule rule) {
        String sampleProviderCode = normalizeProviderCode(sample.getProviderCode());
        boolean providerMatches =
                Objects.isNull(rule.getProviderCode()) || Objects.equals(rule.getProviderCode(), sampleProviderCode);
        boolean modelMatches =
                Objects.isNull(rule.getModelCode()) || Objects.equals(rule.getModelCode(), sample.getModelCode());
        if (!providerMatches || !modelMatches) {
            log.info(Messages.get(
                    "log.application_core.common.error.rule.error_log_rule_conversion_service.8",
                    sample.getId(),
                    rule.getProviderCode(),
                    rule.getModelCode()));
            throw new ServiceException(
                    Messages.get("error.application_core.common.error.rule.error_log_rule_conversion_service.8"));
        }
    }

    private String normalizeProviderCode(String providerCode) {
        return StrUtil.isBlank(providerCode) || GLOBAL_PROVIDER_PLACEHOLDER.equals(providerCode) ? null : providerCode;
    }

    private String buildDraftPattern(String rawMessage) {
        if (StrUtil.isBlank(rawMessage)) {
            return "";
        }
        String firstLine = rawMessage
                .strip()
                .lines()
                .map(String::trim)
                .filter(StrUtil::isNotBlank)
                .findFirst()
                .orElse("");
        return firstLine.length() > DRAFT_PATTERN_MAX_CHARS
                ? firstLine.substring(0, DRAFT_PATTERN_MAX_CHARS)
                : firstLine;
    }
}
