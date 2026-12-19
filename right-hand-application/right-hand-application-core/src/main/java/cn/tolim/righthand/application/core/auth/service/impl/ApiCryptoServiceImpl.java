package cn.tolim.righthand.application.core.auth.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.auth.CryptoPublicKeyVO;
import cn.tolim.righthand.application.core.auth.service.ApiCryptoService;
import cn.tolim.righthand.communal.integration.crypto.config.ApiCryptoConfig;
import cn.tolim.righthand.communal.integration.crypto.core.ApiCryptoConfigProvider;
import cn.tolim.righthand.support.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ApiCryptoServiceImpl implements ApiCryptoService {

    private final ObjectProvider<ApiCryptoConfigProvider> configProviderProvider;

    @Override
    public CryptoPublicKeyVO getPublicKey() {
        ApiCryptoConfigProvider provider = configProviderProvider.getIfAvailable();
        if (provider == null) {
            log.error("接口加密公钥下发失败: 配置提供者未装配");
            throw new ServiceException("密钥未配置");
        }
        ApiCryptoConfig config = provider.getConfig();
        if (!config.isEnabled()) {
            log.info("接口加密公钥下发: 当前未开启接口加密");
            throw new ServiceException("未启用加密");
        }
        if (StrUtil.isBlank(config.getPublicKey())) {
            log.error("接口加密公钥下发失败: 未配置 right_hand_config:api_crypto.public_key");
            throw new ServiceException("密钥未配置");
        }
        return new CryptoPublicKeyVO(config.getPublicKey(), System.currentTimeMillis());
    }
}
