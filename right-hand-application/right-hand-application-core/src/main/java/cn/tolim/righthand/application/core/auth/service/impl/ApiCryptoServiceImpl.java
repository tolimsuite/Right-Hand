package cn.tolim.righthand.application.core.auth.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.auth.CryptoPublicKeyVO;
import cn.tolim.righthand.application.core.auth.service.ApiCryptoService;
import cn.tolim.righthand.communal.integration.crypto.config.ApiCryptoConfig;
import cn.tolim.righthand.communal.integration.crypto.core.ApiCryptoConfigProvider;
import cn.tolim.righthand.support.i18n.Messages;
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
            log.warn(Messages.get("log.application_core.auth.service.impl.api_crypto_service_impl.1"));
            return new CryptoPublicKeyVO(null, System.currentTimeMillis());
        }
        ApiCryptoConfig config = provider.getConfig();
        if (!config.isEnabled()) {
            log.info(Messages.get("log.application_core.auth.service.impl.api_crypto_service_impl.2"));
            return new CryptoPublicKeyVO(null, System.currentTimeMillis());
        }
        if (StrUtil.isBlank(config.getPublicKey())) {
            log.warn(Messages.get("log.application_core.auth.service.impl.api_crypto_service_impl.3"));
            return new CryptoPublicKeyVO(null, System.currentTimeMillis());
        }
        return new CryptoPublicKeyVO(config.getPublicKey(), System.currentTimeMillis());
    }
}
