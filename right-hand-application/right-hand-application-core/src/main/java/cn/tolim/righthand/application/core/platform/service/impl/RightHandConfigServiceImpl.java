package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandConfig;
import cn.tolim.righthand.application.core.platform.mapper.RightHandConfigMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.application.core.vo.ChatConfigVO;
import cn.tolim.righthand.communal.integration.core.service.ConfigService;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.communal.utils.StringUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class RightHandConfigServiceImpl extends ServiceImpl<RightHandConfigMapper, RightHandConfig>
        implements IRightHandConfigService, ConfigService {
    private static final String MODEL_PRICE_CATEGORY = "media";
    private static final String MODEL_PRICE_KEY = "ai_billing_global_multiplier";
    private static final BigDecimal MAX_MODEL_PRICE_MULTIPLIER = new BigDecimal("100000");

    @Autowired
    private RightHandConfigMapper rightHandConfigMapper;

    @Override
    public RightHandConfig selectRightHandConfigById(Long id) {
        RightHandConfig config = this.getById(id);
        rejectDiagnosticConfig(config);
        return config;
    }

    @Override
    public List<RightHandConfig> selectRightHandConfigList(RightHandConfig rightHandConfig) {
        LambdaQueryWrapper<RightHandConfig> lambdaQueryWrapper = Wrappers.lambdaQuery();
        lambdaQueryWrapper.notIn(RightHandConfig::getCategory, "error_diagnostics", "storage_sync", "local_storage");
        if (rightHandConfig != null) {
            if (StringUtils.isNotEmpty(rightHandConfig.getCategory())) {
                lambdaQueryWrapper.eq(RightHandConfig::getCategory, rightHandConfig.getCategory());
            }
            if (StringUtils.isNotEmpty(rightHandConfig.getConfigName())) {
                lambdaQueryWrapper.like(RightHandConfig::getConfigName, rightHandConfig.getConfigName());
            }
            if (StringUtils.isNotEmpty(rightHandConfig.getConfigValue())) {
                lambdaQueryWrapper.like(RightHandConfig::getConfigValue, rightHandConfig.getConfigValue());
            }
            if (StringUtils.isNotEmpty(rightHandConfig.getConfigDict())) {
                lambdaQueryWrapper.like(RightHandConfig::getConfigDict, rightHandConfig.getConfigDict());
            }
            if (rightHandConfig.getTenantId() != null) {
                lambdaQueryWrapper.eq(RightHandConfig::getTenantId, rightHandConfig.getTenantId());
            }
        }
        lambdaQueryWrapper.eq(RightHandConfig::getDelFlag, "0");
        lambdaQueryWrapper.orderByAsc(RightHandConfig::getOrderNum);
        return this.list(lambdaQueryWrapper);
    }

    @Override
    public int insertRightHandConfig(RightHandConfig rightHandConfig) {
        rejectDiagnosticConfig(rightHandConfig);
        validateConfigValue(
                rightHandConfig.getCategory(), rightHandConfig.getConfigName(), rightHandConfig.getConfigValue());
        rightHandConfig.setCreateBy(currentOperator());
        rightHandConfig.setCreateTime(DateUtils.getNowDate());
        return this.save(rightHandConfig) ? 1 : 0;
    }

    @Override
    public int updateRightHandConfig(RightHandConfig rightHandConfig) {
        RightHandConfig existing = rightHandConfig.getId() == null ? null : this.getById(rightHandConfig.getId());
        rejectDiagnosticConfig(existing);
        rejectDiagnosticConfig(rightHandConfig);
        String category = StringUtils.isBlank(rightHandConfig.getCategory()) && existing != null
                ? existing.getCategory()
                : rightHandConfig.getCategory();
        String configName = StringUtils.isBlank(rightHandConfig.getConfigName()) && existing != null
                ? existing.getConfigName()
                : rightHandConfig.getConfigName();
        validateConfigValue(category, configName, rightHandConfig.getConfigValue());
        rightHandConfig.setUpdateBy(currentOperator());
        rightHandConfig.setUpdateTime(DateUtils.getNowDate());
        return this.updateById(rightHandConfig) ? 1 : 0;
    }

    @Override
    public int deleteRightHandConfigByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        this.list(Wrappers.<RightHandConfig>lambdaQuery()
                        .select(RightHandConfig::getId, RightHandConfig::getCategory)
                        .in(RightHandConfig::getId, Arrays.asList(ids)))
                .forEach(this::rejectDiagnosticConfig);
        return this.removeByIds(Arrays.asList(ids)) ? 1 : 0;
    }

    @Override
    public int deleteRightHandConfigById(Long id) {
        if (id == null) {
            return 0;
        }
        rejectDiagnosticConfig(this.getById(id));
        return this.removeById(id) ? 1 : 0;
    }

    @Override
    public String getConfigValue(String category, String configKey) {
        LambdaQueryWrapper<RightHandConfig> lqw = Wrappers.lambdaQuery();
        lqw.select(RightHandConfig::getId, RightHandConfig::getConfigValue);
        lqw.eq(RightHandConfig::getCategory, category);
        lqw.eq(RightHandConfig::getConfigName, configKey);
        lqw.eq(RightHandConfig::getDelFlag, "0");
        lqw.orderByDesc(RightHandConfig::getId);
        lqw.last("LIMIT 1");
        RightHandConfig rightHandConfig = this.list(lqw).stream().findFirst().orElse(null);
        if (Objects.isNull(rightHandConfig)) {
            return null;
        }
        return rightHandConfig.getConfigValue();
    }

    @Override
    public Map<String, String> getConfigValues(String category) {
        ChatConfigVO bo = new ChatConfigVO();
        bo.setCategory(category);
        LambdaQueryWrapper<RightHandConfig> lqw = buildQueryWrapper(bo);
        List<RightHandConfig> list = this.list(lqw);
        if (CollectionUtil.isEmpty(list)) {
            throw new RuntimeException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_config_service_impl.1"));
        }
        Map<String, String> configMap = list.stream()
                .collect(Collectors.toMap(
                        RightHandConfig::getConfigName, RightHandConfig::getConfigValue, (v1, v2) -> v2));

        return configMap;
    }

    @Override
    public void upsertConfigValue(String category, String configName, String configValue) {
        validateConfigValue(category, configName, configValue);
        LambdaQueryWrapper<RightHandConfig> lqw = Wrappers.lambdaQuery();
        lqw.eq(RightHandConfig::getCategory, category);
        lqw.eq(RightHandConfig::getConfigName, configName);
        lqw.orderByDesc(RightHandConfig::getId);
        lqw.last("LIMIT 1");
        RightHandConfig existing = this.list(lqw).stream().findFirst().orElse(null);
        String operator = currentOperator();
        if (Objects.nonNull(existing)) {
            existing.setConfigValue(configValue);
            existing.setDelFlag("0");
            existing.setUpdateBy(operator);
            existing.setUpdateTime(DateUtils.getNowDate());
            this.updateById(existing);
            return;
        }
        RightHandConfig config = new RightHandConfig();
        config.setCategory(category);
        config.setConfigName(configName);
        config.setConfigValue(configValue);
        config.setDelFlag("0");
        config.setCreateBy(operator);
        config.setCreateTime(DateUtils.getNowDate());
        this.save(config);
    }

    @Override
    public void recordStorageSynchronization(String fingerprint) {
        upsertConfigValue("storage_sync", "fingerprint", fingerprint);
    }

    private String currentOperator() {
        try {
            String username = SecurityUtils.getUsername();
            return StringUtils.isBlank(username) ? "system" : username;
        } catch (Exception e) {
            return "system";
        }
    }

    private void validateConfigValue(String category, String configName, String configValue) {
        if ("realtime".equals(category) && "allowed_origins".equals(configName)) {
            try {
                cn.tolim.righthand.communal.utils.RealtimeOrigins.parse(configValue);
            } catch (IllegalArgumentException error) {
                throw new ServiceException(error.getMessage());
            }
        }
        if ("script".equals(category)
                && ("script_series_max_chars".equals(configName) || "script_episode_max_chars".equals(configName))) {
            try {
                int value = Integer.parseInt(configValue.trim());
                if (value < 1 || value > 1_000_000) throw new NumberFormatException();
            } catch (RuntimeException invalid) {
                throw new ServiceException(
                        Messages.get("error.application_core.platform.service.impl.right_hand_config_service_impl.2"));
            }
        }
        validateModelPriceMultiplier(category, configName, configValue);
    }

    private void validateModelPriceMultiplier(String category, String configName, String configValue) {
        if (!MODEL_PRICE_CATEGORY.equals(category) || !MODEL_PRICE_KEY.equals(configName)) {
            return;
        }
        try {
            BigDecimal multiplier = new BigDecimal(configValue);
            if (multiplier.compareTo(BigDecimal.ZERO) <= 0 || multiplier.compareTo(MAX_MODEL_PRICE_MULTIPLIER) > 0) {
                throw new NumberFormatException("out of range");
            }
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.platform.service.impl.right_hand_config_service_impl.1", configValue),
                    e);
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_config_service_impl.3"));
        }
    }

    private LambdaQueryWrapper<RightHandConfig> buildQueryWrapper(ChatConfigVO vo) {
        Map<String, Object> params = vo.getParams();
        LambdaQueryWrapper<RightHandConfig> lqw = Wrappers.lambdaQuery();
        lqw.eq(StringUtils.isNotBlank(vo.getCategory()), RightHandConfig::getCategory, vo.getCategory());
        lqw.like(StringUtils.isNotBlank(vo.getConfigName()), RightHandConfig::getConfigName, vo.getConfigName());
        lqw.eq(StringUtils.isNotBlank(vo.getConfigValue()), RightHandConfig::getConfigValue, vo.getConfigValue());
        lqw.eq(StringUtils.isNotBlank(vo.getConfigDict()), RightHandConfig::getConfigDict, vo.getConfigDict());
        lqw.eq(RightHandConfig::getDelFlag, "0");
        lqw.orderByAsc(RightHandConfig::getId);
        return lqw;
    }

    private void rejectDiagnosticConfig(RightHandConfig config) {
        if (config != null && "local_storage".equals(config.getCategory()))
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_config_service_impl.4"));

        if (config != null
                && ("error_diagnostics".equals(config.getCategory()) || "storage_sync".equals(config.getCategory()))) {
            throw new ServiceException(
                    "storage_sync".equals(config.getCategory())
                            ? Messages.get(
                                    "error.application_core.platform.service.impl.right_hand_config_service_impl.5")
                            : Messages.get(
                                    "error.application_core.platform.service.impl.right_hand_config_service_impl.6"));
        }
    }
}
