package cn.tolim.righthand.application.core.platform.service.impl;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiModelMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiProviderMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.communal.utils.GatewayUrlUtils;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.net.URI;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class RightHandAiProviderServiceImpl extends ServiceImpl<RightHandAiProviderMapper, RightHandAiProvider>
        implements IRightHandAiProviderService {
    @org.springframework.beans.factory.annotation.Autowired
    private RightHandAiModelMapper modelMapper;

    private static final String KLING_PROVIDER_CODE = "kling";
    private static final String STATUS_ENABLED = "0";

    private static final String STATUS_DISABLED = "1";

    @Override
    public RightHandAiProvider selectRightHandAiProviderById(Long id) {
        return this.getById(id);
    }

    @Override
    public List<RightHandAiProvider> selectRightHandAiProviderList(RightHandAiProvider rightHandAiProvider) {
        LambdaQueryWrapper<RightHandAiProvider> wrapper = Wrappers.lambdaQuery();
        if (rightHandAiProvider != null) {
            if (StrUtil.isNotBlank(rightHandAiProvider.getProviderName())) {
                wrapper.like(RightHandAiProvider::getProviderName, rightHandAiProvider.getProviderName());
            }
            if (StrUtil.isNotBlank(rightHandAiProvider.getProviderCode())) {
                wrapper.like(RightHandAiProvider::getProviderCode, rightHandAiProvider.getProviderCode());
            }
            if (StrUtil.isNotBlank(rightHandAiProvider.getStatus())) {
                wrapper.eq(RightHandAiProvider::getStatus, rightHandAiProvider.getStatus());
            }
        }
        wrapper.orderByDesc(RightHandAiProvider::getId);
        return this.list(wrapper);
    }

    @Override
    public int insertRightHandAiProvider(RightHandAiProvider rightHandAiProvider) {
        normalizePresentation(rightHandAiProvider, true);
        normalizeIntegration(rightHandAiProvider, null);
        validateAndNormalizeBaseUrl(rightHandAiProvider);
        validateAndNormalizeTaskQuerySuffix(rightHandAiProvider);
        validateAccountOperations(rightHandAiProvider);
        validateKlingConfiguration(rightHandAiProvider);
        rightHandAiProvider.setDelFlag("0");
        if (rightHandAiProvider.getStatus() == null
                || rightHandAiProvider.getStatus().isBlank()) {
            rightHandAiProvider.setStatus("0");
        }
        rightHandAiProvider.setCreateTime(DateUtils.getNowDate());
        return this.save(rightHandAiProvider) ? 1 : 0;
    }

    @Override
    public int updateRightHandAiProvider(RightHandAiProvider rightHandAiProvider) {
        normalizePresentation(rightHandAiProvider, false);
        validateAndNormalizeBaseUrl(rightHandAiProvider);
        validateAndNormalizeTaskQuerySuffix(rightHandAiProvider);
        RightHandAiProvider before =
                rightHandAiModelSafeLoad(rightHandAiProvider == null ? null : rightHandAiProvider.getId());
        validateAccountOperations(rightHandAiProvider);
        if (before != null
                && rightHandAiProvider.getIntegrationType() != null
                && !Objects.equals(before.getIntegrationType(), rightHandAiProvider.getIntegrationType())
                && modelMapper.selectCount(Wrappers.<RightHandAiModel>lambdaQuery()
                                .eq(RightHandAiModel::getProviderId, before.getId())
                                .eq(RightHandAiModel::getDelFlag, "0"))
                        > 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_ai_provider_service_impl.1"));
        }
        if (before != null
                && "NEW_API".equals(before.getIntegrationType())
                && !Objects.equals(before.getBaseUrl(), rightHandAiProvider.getBaseUrl())
                && modelMapper.selectCount(Wrappers.<RightHandAiModel>lambdaQuery()
                                .eq(RightHandAiModel::getProviderId, before.getId())
                                .eq(RightHandAiModel::getDelFlag, "0"))
                        > 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_ai_provider_service_impl.2"));
        }
        normalizeIntegration(rightHandAiProvider, before);
        validateKlingConfiguration(mergeProviderForValidation(before, rightHandAiProvider));
        rightHandAiProvider.setUpdateTime(DateUtils.getNowDate());
        return this.updateById(rightHandAiProvider) ? 1 : 0;
    }

    @Override
    public int updateRightHandAiProviderStatus(Long id, String status, String updateBy) {
        if (Objects.isNull(id)) {
            log.error(Messages.get("log.application_core.platform.service.impl.right_hand_ai_provider_service_impl.1"));
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_ai_provider_service_impl.3"));
        }
        if (!Objects.equals(STATUS_ENABLED, status) && !Objects.equals(STATUS_DISABLED, status)) {
            log.error(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_ai_provider_service_impl.2", id, status));
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_ai_provider_service_impl.4"));
        }
        RightHandAiProvider updateProvider = new RightHandAiProvider();
        updateProvider.setId(id);
        updateProvider.setStatus(status);
        updateProvider.setUpdateTime(DateUtils.getNowDate());
        updateProvider.setUpdateBy(updateBy);
        return this.updateById(updateProvider) ? 1 : 0;
    }

    @Override
    public int deleteRightHandAiProviderByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        return this.removeByIds(Arrays.asList(ids)) ? 1 : 0;
    }

    @Override
    public int deleteRightHandAiProviderById(Long id) {
        if (id == null) {
            return 0;
        }
        return this.removeById(id) ? 1 : 0;
    }

    private void validateAndNormalizeBaseUrl(RightHandAiProvider rightHandAiProvider) {
        if (Objects.isNull(rightHandAiProvider) || StrUtil.isBlank(rightHandAiProvider.getBaseUrl())) {
            log.error(Messages.get("log.application_core.platform.service.impl.right_hand_ai_provider_service_impl.3"));
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_ai_provider_service_impl.5"));
        }
        String baseUrl = rightHandAiProvider.getBaseUrl().trim();
        if (!GatewayUrlUtils.isBaseGatewayUrl(baseUrl)) {
            log.error(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_ai_provider_service_impl.4", baseUrl));
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_ai_provider_service_impl.6"));
        }
        rightHandAiProvider.setBaseUrl(GatewayUrlUtils.normalizeBaseGatewayUrl(baseUrl));
    }

    private void validateAndNormalizeTaskQuerySuffix(RightHandAiProvider rightHandAiProvider) {
        if (Objects.isNull(rightHandAiProvider) || StrUtil.isBlank(rightHandAiProvider.getTaskQuerySuffix())) {
            return;
        }
        try {
            rightHandAiProvider.setTaskQuerySuffix(
                    ProviderEndpointUtils.normalizeTaskQueryTemplate(rightHandAiProvider.getTaskQuerySuffix()));
        } catch (IllegalArgumentException ex) {
            log.error(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_ai_provider_service_impl.5",
                    rightHandAiProvider.getProviderCode(),
                    ex.getMessage()));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.impl.minimax_h3_video_provider_client.2"));
        }
    }

    private void normalizeIntegration(RightHandAiProvider provider, RightHandAiProvider before) {
        String type = provider.getIntegrationType() != null
                ? provider.getIntegrationType()
                : before == null ? "NATIVE" : before.getIntegrationType();
        if (type == null) type = "NATIVE";
        if (!"NATIVE".equals(type) && !"NEW_API".equals(type)) {
            log.info(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_ai_provider_service_impl.6",
                    provider.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_ai_provider_service_impl.7"));
        }
        provider.setIntegrationType(type);
        boolean accountEnabled = "NEW_API".equals(type)
                && Boolean.TRUE.equals(
                        provider.getNewApiSystemTokenEnabled() != null
                                ? provider.getNewApiSystemTokenEnabled()
                                : before == null ? false : before.getNewApiSystemTokenEnabled());
        provider.setNewApiSystemTokenEnabled(accountEnabled);
        if (before == null && accountEnabled && provider.getApiKey() == null) {
            provider.setApiKey("");
        }
        if (!accountEnabled) {
            if ("NEW_API".equals(type)
                    && StrUtil.isBlank(provider.getApiKey())
                    && (before == null || StrUtil.isBlank(before.getApiKey()))) {
                throw new ServiceException(Messages.get(
                        "error.application_core.platform.service.impl.right_hand_ai_provider_service_impl.8"));
            }
            provider.setNewApiAccessToken("");
            provider.setNewApiUserId(0L);
        } else {
            boolean changedOrigin = before != null && !Objects.equals(before.getBaseUrl(), provider.getBaseUrl());
            String token = StrUtil.isNotBlank(provider.getNewApiAccessToken())
                    ? provider.getNewApiAccessToken().trim()
                    : changedOrigin || before == null ? null : before.getNewApiAccessToken();
            if (StrUtil.isBlank(token) || token.length() > 4096 || token.contains("\r") || token.contains("\n")) {
                log.info(Messages.get(
                        "log.application_core.platform.service.impl.right_hand_ai_provider_service_impl.7",
                        provider.getId()));
                throw new ServiceException(Messages.get(
                        "error.application_core.platform.service.impl.right_hand_ai_provider_service_impl.9"));
            }
            provider.setNewApiAccessToken(token);
        }
        if ("NEW_API".equals(type)) {
            provider.setProviderCategory("AGGREGATOR");
            provider.setAuthHeader("Authorization");
            provider.setAuthPrefix("Bearer ");
        }
    }

    private void validateAccountOperations(RightHandAiProvider provider) {
        if (provider == null || provider.getAccountOperationsJson() == null) return;
        try {
            if (provider.getAccountOperationsJson().length() > 4000) throw new IllegalArgumentException();
            com.alibaba.fastjson2.JSONObject paths =
                    com.alibaba.fastjson2.JSON.parseObject(provider.getAccountOperationsJson());
            if (paths == null) throw new IllegalArgumentException();
            for (String key : paths.keySet()) {
                if (!java.util.Set.of("balancePath", "servicesPath", "usagePath")
                                .contains(key)
                        || !(paths.get(key) instanceof String value)) throw new IllegalArgumentException();
                paths.put(key, ProviderEndpointUtils.normalizeSubmitPath(value));
            }
            provider.setAccountOperationsJson(paths.toJSONString());
        } catch (Exception invalid) {
            throw new ServiceException(Messages.get(
                    "error.application_core.platform.service.impl.right_hand_ai_provider_service_impl.10"));
        }
    }

    private void normalizePresentation(RightHandAiProvider provider, boolean creating) {
        if (creating && provider.getProviderCategory() == null) provider.setProviderCategory("AGGREGATOR");
        String category = provider.getProviderCategory();
        if (category != null && !Objects.equals(category, "AGGREGATOR") && !Objects.equals(category, "OFFICIAL")) {
            log.info(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_ai_provider_service_impl.8",
                    provider.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.platform.service.impl.right_hand_ai_provider_service_impl.11"));
        }
        if (creating && provider.getDisplayOrder() == null) provider.setDisplayOrder(100);
        if (provider.getDisplayOrder() != null
                && (provider.getDisplayOrder() < 0 || provider.getDisplayOrder() > 9999)) {
            log.info(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_ai_provider_service_impl.9",
                    provider.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.platform.service.impl.right_hand_ai_provider_service_impl.12"));
        }
    }

    private RightHandAiProvider rightHandAiModelSafeLoad(Long id) {
        return id == null ? null : this.getById(id);
    }

    private RightHandAiProvider mergeProviderForValidation(RightHandAiProvider before, RightHandAiProvider update) {
        if (before == null || update == null) {
            return update;
        }
        RightHandAiProvider effective = new RightHandAiProvider();
        effective.setProviderCode(
                StrUtil.isBlank(update.getProviderCode()) ? before.getProviderCode() : update.getProviderCode());
        effective.setBaseUrl(StrUtil.isBlank(update.getBaseUrl()) ? before.getBaseUrl() : update.getBaseUrl());
        effective.setApiSecret(StrUtil.isBlank(update.getApiSecret()) ? before.getApiSecret() : update.getApiSecret());
        effective.setSupportsCallback(
                update.getSupportsCallback() == null ? before.getSupportsCallback() : update.getSupportsCallback());
        effective.setScheduleStrategyJson(
                StrUtil.isBlank(update.getScheduleStrategyJson())
                        ? before.getScheduleStrategyJson()
                        : update.getScheduleStrategyJson());
        return effective;
    }

    void validateKlingConfiguration(RightHandAiProvider provider) {
        if (provider == null || !KLING_PROVIDER_CODE.equalsIgnoreCase(StrUtil.trim(provider.getProviderCode()))) {
            return;
        }
        if (StrUtil.isBlank(provider.getScheduleStrategyJson())) {
            return;
        }
        final cn.hutool.json.JSONObject strategy;
        try {
            if (!JSONUtil.isTypeJSONObject(provider.getScheduleStrategyJson())) {
                throw new IllegalArgumentException("not an object");
            }
            strategy = JSONUtil.parseObj(provider.getScheduleStrategyJson());
        } catch (Exception ex) {
            log.warn("Kling provider rejected: invalid schedule strategy JSON, providerId={}", provider.getId());
            throw new ServiceException(Messages.get(
                    "error.application_core.platform.service.impl.right_hand_ai_provider_service_impl.13"));
        }
        boolean callbackFirst = "CALLBACK_FIRST".equalsIgnoreCase(strategy.getStr("dispatchMode"));
        boolean callbackEnabled =
                Boolean.TRUE.equals(provider.getSupportsCallback()) && strategy.getBool("supportsCallback", true);
        if (!callbackFirst || !callbackEnabled) {
            return;
        }
        String callbackUrl = strategy.getStr("callbackBaseUrl");
        if (!isValidKlingCallbackUrl(callbackUrl)) {
            log.warn("Kling provider rejected: invalid callback route, providerId={}", provider.getId());
            throw new ServiceException(Messages.get(
                    "error.application_core.platform.service.impl.right_hand_ai_provider_service_impl.14"));
        }
        if (!hasValidWebhookSecret(provider.getApiSecret())) {
            log.warn("Kling provider rejected: invalid webhook secret, providerId={}", provider.getId());
            throw new ServiceException(Messages.get(
                    "error.application_core.platform.service.impl.right_hand_ai_provider_service_impl.15"));
        }
    }

    private boolean isValidKlingCallbackUrl(String value) {
        if (!isValidHttpUrl(value)) {
            return false;
        }
        URI uri = URI.create(value.trim());
        return "https".equalsIgnoreCase(uri.getScheme())
                && StrUtil.removeSuffix(uri.getPath(), "/").endsWith(API_PATH + "/media/callback/kling");
    }

    private boolean isValidHttpUrl(String value) {
        if (StrUtil.isBlank(value)) {
            return false;
        }
        try {
            URI uri = URI.create(value.trim());
            return ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    && StrUtil.isNotBlank(uri.getHost())
                    && uri.getUserInfo() == null
                    && uri.getFragment() == null;
        } catch (Exception ex) {
            return false;
        }
    }

    private boolean hasValidWebhookSecret(String secrets) {
        if (StrUtil.isBlank(secrets)) {
            return false;
        }
        for (String raw : secrets.split("[,;\\r\\n]+")) {
            String value = StrUtil.trim(raw);
            if (StrUtil.startWith(value, "whsec_")) {
                try {
                    if (Base64.getDecoder().decode(value.substring("whsec_".length())).length > 0) {
                        return true;
                    }
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        return false;
    }
}
