package cn.tolim.righthand.application.core.auth.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.auth.CryptoPublicKeyVO;
import cn.tolim.righthand.application.core.auth.service.ApiCryptoService;
import cn.tolim.righthand.application.core.auth.service.PublicConfigService;
import cn.tolim.righthand.application.core.platform.domain.RightHandConfig;
import cn.tolim.righthand.application.core.platform.domain.vo.AdminBrandConfigVO;
import cn.tolim.righthand.application.core.platform.service.IAdminBrandConfigService;
import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.application.core.script.service.ScriptLimitsService;
import cn.tolim.righthand.support.exception.ServiceException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PublicConfigServiceImpl implements PublicConfigService {
    private final IRightHandConfigService configService;
    private final IAdminBrandConfigService adminBrandConfigService;
    private final ScriptLimitsService scriptLimitsService;
    private final ApiCryptoService apiCryptoService;

    @Override
    public Map<String, Object> publicConfig() {
        Map<String, Object> result = new LinkedHashMap<>();
        ScriptLimitsService.Limits limits = scriptLimitsService.current();
        result.put(
                "scriptLimits",
                Map.of(
                        "seriesMaxChars", limits.seriesMaxChars(),
                        "episodeMaxChars", limits.episodeMaxChars(),
                        "movieMaxChars", limits.movieMaxChars()));
        Map<String, Object> basic = new LinkedHashMap<>();
        RightHandConfig query = new RightHandConfig();
        query.setCategory("basic");
        List<RightHandConfig> configured = configService.selectRightHandConfigList(query);
        if (configured != null) {
            for (RightHandConfig item : configured) {
                if (item == null || StrUtil.isBlank(item.getConfigName())) continue;
                basic.put(item.getConfigName(), item.getConfigValue() == null ? "" : item.getConfigValue());
            }
        }
        AdminBrandConfigVO brand = adminBrandConfigService.getPublicConfig();
        if (brand != null) {
            if (StrUtil.isNotBlank(brand.getSiteName())) {
                basic.putIfAbsent("site_name", brand.getSiteName());
            }
            Map<String, Object> brandView = new LinkedHashMap<>();
            brandView.put("platformLogoUrl", brand.getPlatformLogoUrl());
            brandView.put("faviconUrl", brand.getFaviconUrl());
            result.put("brand", brandView);
        }
        if (StrUtil.isBlank(StrUtil.toStringOrNull(basic.get("site_name")))) {
            basic.put("site_name", "右手 AI");
        }
        result.put("basic", basic);
        try {
            CryptoPublicKeyVO key = apiCryptoService.getPublicKey();
            Map<String, Object> crypto = new LinkedHashMap<>();
            boolean enabled = key != null && StrUtil.isNotBlank(key.getPublicKey());
            crypto.put("enabled", enabled);
            crypto.put("publicKey", enabled ? key.getPublicKey() : null);
            if (enabled) crypto.put("algorithm", key.getAlgorithm());
            result.put("crypto", crypto);
        } catch (ServiceException disabled) {
            // Encryption is optional in local/RightHand deployments. This is a normal public state, not a 500.
            Map<String, Object> crypto = new LinkedHashMap<>();
            crypto.put("enabled", false);
            crypto.put("publicKey", null);
            result.put("crypto", crypto);
        }
        result.put("serverTime", System.currentTimeMillis());
        return result;
    }
}
