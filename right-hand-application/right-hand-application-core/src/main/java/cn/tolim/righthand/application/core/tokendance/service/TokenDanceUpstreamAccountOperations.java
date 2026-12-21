package cn.tolim.righthand.application.core.tokendance.service;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.service.spi.ProviderUpstreamAccountOperationsExtension;
import cn.tolim.righthand.application.core.tokendance.client.TokenDancePortalClient;
import cn.tolim.righthand.application.core.tokendance.model.TokenDanceAccountModels;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class TokenDanceUpstreamAccountOperations implements ProviderUpstreamAccountOperationsExtension {
    private static final String PROVIDER_CODE = "tokendance";

    private final ITokenDanceAccountService accountService;

    @Override
    public boolean supports(String providerCode) {
        return PROVIDER_CODE.equalsIgnoreCase(StrUtil.trim(providerCode));
    }

    @Override
    public Map<String, Object> capabilities(RightHandAiProvider provider) {
        TokenDanceAccountModels.CredentialView credential = accountService.credentialStatus(provider.getId());
        Map<String, Object> result = new LinkedHashMap<>(balanceCapabilities(provider));
        result.put("credentialBound", credential.isBound());
        result.put("credentialReady", credential.isBound());
        result.put("credentialVersion", credential.getCredentialVersion());
        return Collections.unmodifiableMap(result);
    }

    @Override
    public Map<String, Object> balanceCapabilities(RightHandAiProvider provider) {
        return Map.of(
                "balance",
                true,
                "upstreamTasks",
                false,
                "balanceUnit",
                "CNY",
                "balancePath",
                TokenDancePortalClient.BALANCE_PATH,
                "balanceSourceUnit",
                "microCNY",
                "supportsTimeRange",
                false,
                "balanceDelayNotice",
                "余额来自 TokenDance 官方账户接口");
    }

    @Override
    public Map<String, Object> balance(
            RightHandAiProvider provider, Long startTime, Long endTime, String resourcePackName) {
        if (startTime != null || endTime != null || StrUtil.isNotBlank(resourcePackName)) {
            log.info(Messages.get(
                    "log.application_core.tokendance.service.token_dance_upstream_account_operations.1",
                    provider.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.tokendance.service.token_dance_upstream_account_operations.1"));
        }
        TokenDanceAccountModels.BalanceView balance = accountService.queryBalance(provider.getId(), false);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("balance", balance.getBalance());
        result.put("availableBalance", balance.getBalance());
        result.put("credits", balance.getTotalCredits());
        result.put("creditsUsed", balance.getCreditsUsed());
        result.put("unit", balance.getUnit());
        result.put("sourceUnit", balance.getSourceUnit());
        result.put("credentialVersion", balance.getCredentialVersion());
        result.put(
                "queriedAt",
                balance.getQueriedAt() == null ? null : balance.getQueriedAt().getTime());
        return Collections.unmodifiableMap(result);
    }
}
