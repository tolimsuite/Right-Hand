package cn.tolim.righthand.application.core.common.error.rule;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandErrorLog;
import cn.tolim.righthand.application.core.platform.domain.RightHandProviderErrorRule;
import cn.tolim.righthand.application.core.platform.mapper.RightHandErrorLogMapper;
import cn.tolim.righthand.support.exception.ServiceException;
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
            log.info("[ErrorRuleConvert] 规则参数缺失, errorLogId={}", errorLogId);
            throw new ServiceException("规则参数缺失");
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
            log.info("[ErrorRuleConvert] 转换规则未启用, errorLogId={}", errorLogId);
            throw new ServiceException("请先启用规则");
        }
        ensureScopeMatches(sample, rule);

        int httpStatus = Objects.isNull(sample.getHttpStatus()) ? -1 : sample.getHttpStatus();
        if (!errorRuleEngine.matches(rule, httpStatus, sample.getRawMessage())) {
            log.info("[ErrorRuleConvert] 新规则未命中来源样本, errorLogId={}, matchType={}", errorLogId, rule.getMatchType());
            throw new ServiceException("规则未命中样本");
        }

        Long ruleId = errorRuleService.add(rule, operator);
        RightHandErrorLog update = new RightHandErrorLog();
        update.setId(sample.getId());
        update.setMatchedRuleId(ruleId);
        update.setMatchedErrorCode(rule.getErrorCode());
        if (errorLogMapper.updateById(update) != 1) {
            log.error("[ErrorRuleConvert] 样本状态更新失败, errorLogId={}, ruleId={}", errorLogId, ruleId);
            throw new ServiceException("样本更新失败");
        }
        return ruleId;
    }

    private RightHandErrorLog getSample(Long errorLogId, boolean forUpdate) {
        if (Objects.isNull(errorLogId)) {
            log.info("[ErrorRuleConvert] 样本ID缺失");
            throw new ServiceException("样本ID缺失");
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
        RightHandErrorLog sample = errorLogMapper.selectOne(query);
        if (Objects.isNull(sample)) {
            log.info("[ErrorRuleConvert] 样本不存在, errorLogId={}", errorLogId);
            throw new ServiceException("样本不存在");
        }
        return sample;
    }

    private void ensureUnmatched(RightHandErrorLog sample) {
        if (Objects.nonNull(sample.getMatchedRuleId())) {
            log.info("[ErrorRuleConvert] 样本已处理, errorLogId={}, ruleId={}", sample.getId(), sample.getMatchedRuleId());
            throw new ServiceException("样本已处理");
        }
    }

    private void ensureScopeMatches(RightHandErrorLog sample, RightHandProviderErrorRule rule) {
        String sampleProviderCode = normalizeProviderCode(sample.getProviderCode());
        boolean providerMatches =
                Objects.isNull(rule.getProviderCode()) || Objects.equals(rule.getProviderCode(), sampleProviderCode);
        boolean modelMatches =
                Objects.isNull(rule.getModelCode()) || Objects.equals(rule.getModelCode(), sample.getModelCode());
        if (!providerMatches || !modelMatches) {
            log.info(
                    "[ErrorRuleConvert] 规则范围未覆盖来源样本, errorLogId={}, providerCode={}, modelCode={}",
                    sample.getId(),
                    rule.getProviderCode(),
                    rule.getModelCode());
            throw new ServiceException("规则范围不匹配");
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
