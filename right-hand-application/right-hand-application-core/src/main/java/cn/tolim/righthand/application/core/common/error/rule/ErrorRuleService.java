package cn.tolim.righthand.application.core.common.error.rule;

import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.platform.domain.RightHandProviderErrorRule;
import cn.tolim.righthand.application.core.platform.mapper.RightHandProviderErrorRuleMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ErrorRuleService {

    private static final String DELETE_BUILTIN_TIP = "内置规则不可删除";
    private static final String RULE_NOT_FOUND = "规则不存在";
    private static final Set<String> VALID_MATCH_TYPES = Set.of(
            ErrorRuleEngine.MATCH_HTTP_STATUS,
            ErrorRuleEngine.MATCH_CODE,
            ErrorRuleEngine.MATCH_KEYWORD,
            ErrorRuleEngine.MATCH_REGEX,
            ErrorRuleEngine.MATCH_JSON_PATH);

    private final RightHandProviderErrorRuleMapper errorRuleMapper;
    private final ErrorRuleCache errorRuleCache;

    public List<RightHandProviderErrorRule> list(
            String providerCode, String modelCode, String errorCode, Integer enabled) {
        LambdaQueryWrapper<RightHandProviderErrorRule> qw = new LambdaQueryWrapper<>();
        if (StringUtils.isNotBlank(providerCode)) {
            qw.eq(RightHandProviderErrorRule::getProviderCode, providerCode);
        }
        if (StringUtils.isNotBlank(modelCode)) {
            qw.eq(RightHandProviderErrorRule::getModelCode, modelCode);
        }
        if (StringUtils.isNotBlank(errorCode)) {
            qw.eq(RightHandProviderErrorRule::getErrorCode, errorCode);
        }
        if (enabled != null) {
            qw.eq(RightHandProviderErrorRule::getEnabled, enabled);
        }
        qw.orderByAsc(RightHandProviderErrorRule::getPriority);
        return errorRuleMapper.selectList(qw);
    }

    public RightHandProviderErrorRule get(Long id) {
        RightHandProviderErrorRule rule = errorRuleMapper.selectById(id);
        if (rule == null) {
            log.warn(Messages.get("log.application_core.common.error.rule.error_rule_service.1", id));
            throw new ServiceException(RULE_NOT_FOUND);
        }
        return rule;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long add(RightHandProviderErrorRule rule, String operator) {
        validate(rule);
        rule.setId(null);
        rule.setIsBuiltin(0);
        if (rule.getEnabled() == null) {
            rule.setEnabled(1);
        }
        if (rule.getPriority() == null) {
            rule.setPriority(100);
        }
        rule.setCreateBy(operator);
        rule.setCreateTime(new Date());
        rule.setUpdateBy(null);
        rule.setUpdateTime(null);
        errorRuleMapper.insert(rule);
        errorRuleCache.refresh(rule.getProviderCode());
        return rule.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(RightHandProviderErrorRule rule, String operator) {
        validate(rule);
        RightHandProviderErrorRule exist = get(rule.getId());
        rule.setIsBuiltin(exist.getIsBuiltin());
        rule.setUpdateBy(operator);
        rule.setUpdateTime(new Date());
        errorRuleMapper.updateById(rule);
        errorRuleCache.refresh(rule.getProviderCode());
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        for (Long id : ids) {
            RightHandProviderErrorRule rule = errorRuleMapper.selectById(id);
            if (rule == null) {
                continue;
            }
            if (Objects.equals(rule.getIsBuiltin(), 1)) {
                log.warn(Messages.get("log.application_core.common.error.rule.error_rule_service.2", id));
                throw new ServiceException(DELETE_BUILTIN_TIP);
            }
        }
        errorRuleMapper.deleteByIds(ids);
        errorRuleCache.rebuild();
    }

    @Transactional(rollbackFor = Exception.class)
    public void toggle(Long id, Integer enabled, String operator) {
        RightHandProviderErrorRule rule = get(id);
        rule.setEnabled(enabled);
        rule.setUpdateBy(operator);
        rule.setUpdateTime(new Date());
        errorRuleMapper.updateById(rule);
        errorRuleCache.refresh(rule.getProviderCode());
    }

    public void rebuildCache() {
        errorRuleCache.rebuild();
    }

    void validate(RightHandProviderErrorRule rule) {
        if (rule == null) {
            log.info(Messages.get("log.application_core.common.error.rule.error_rule_service.3"));
            throw new ServiceException(Messages.get("error.application_core.common.error.rule.error_rule_service.1"));
        }
        if (StringUtils.isBlank(rule.getRuleName())) {
            log.info(Messages.get("log.application_core.common.error.rule.error_rule_service.4"));
            throw new ServiceException(Messages.get("error.application_core.common.error.rule.error_rule_service.2"));
        }
        if (StringUtils.isBlank(rule.getMatchType())) {
            log.info(Messages.get("log.application_core.common.error.rule.error_rule_service.5"));
            throw new ServiceException(Messages.get("error.application_core.common.error.rule.error_rule_service.3"));
        }
        String upperMatchType = rule.getMatchType().toUpperCase();
        if (!VALID_MATCH_TYPES.contains(upperMatchType)) {
            log.warn(Messages.get("log.application_core.common.error.rule.error_rule_service.6", rule.getMatchType()));
            throw new ServiceException(Messages.get("error.application_core.common.error.rule.error_rule_service.4"));
        }
        rule.setMatchType(upperMatchType);
        if (StringUtils.isBlank(rule.getMatchPattern())) {
            log.info(Messages.get("log.application_core.common.error.rule.error_rule_service.7", rule.getRuleName()));
            throw new ServiceException(Messages.get("error.application_core.common.error.rule.error_rule_service.5"));
        }
        if (ErrorRuleEngine.MATCH_REGEX.equals(upperMatchType)) {
            try {
                Pattern.compile(rule.getMatchPattern());
            } catch (PatternSyntaxException pse) {
                log.warn(Messages.get(
                        "log.application_core.common.error.rule.error_rule_service.8",
                        rule.getMatchPattern(),
                        pse.getMessage()));
                throw new ServiceException(
                        Messages.get("error.application_core.common.error.rule.error_rule_service.6"));
            }
        }
        if (ErrorRuleEngine.MATCH_JSON_PATH.equals(upperMatchType) && StringUtils.isBlank(rule.getMatchField())) {
            log.info(Messages.get("log.application_core.common.error.rule.error_rule_service.9", rule.getRuleName()));
            throw new ServiceException(Messages.get("error.application_core.common.error.rule.error_rule_service.1"));
        }
        if (StringUtils.isBlank(rule.getErrorCode())) {
            log.info(Messages.get("log.application_core.common.error.rule.error_rule_service.10", rule.getRuleName()));
            throw new ServiceException(Messages.get("error.application_core.common.error.rule.error_rule_service.7"));
        }
        String errorCode = rule.getErrorCode().trim();
        try {
            TaskErrorCode.valueOf(errorCode);
        } catch (IllegalArgumentException iae) {
            log.warn(Messages.get("log.application_core.common.error.rule.error_rule_service.11", rule.getErrorCode()));
            throw new ServiceException(Messages.get("error.application_core.common.error.rule.error_rule_service.8"));
        }
        rule.setErrorCode(errorCode);
    }
}
