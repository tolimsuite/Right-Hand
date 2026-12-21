package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandConfig;
import cn.tolim.righthand.application.core.platform.domain.vo.AdminBrandConfigVO;
import cn.tolim.righthand.application.core.platform.service.IAdminBrandConfigService;
import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.List;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class AdminBrandConfigServiceImpl implements IAdminBrandConfigService {
    public static final String CATEGORY = "admin_brand";

    public static final String BASIC_CATEGORY = "basic";

    public static final String KEY_SITE_NAME = "site_name";

    public static final String KEY_PLATFORM_LOGO = "platform_logo_url";

    private static final String LEGACY_KEY_LOGIN_LOGO = "login_logo_url";

    private static final String LEGACY_KEY_SIDEBAR_LOGO = "sidebar_logo_url";

    public static final String KEY_FAVICON = "favicon_url";

    @Autowired
    private IRightHandConfigService rightHandConfigService;

    @Override
    public AdminBrandConfigVO getPublicConfig() {
        AdminBrandConfigVO vo = new AdminBrandConfigVO();
        loadBrandImages(vo);
        loadSiteName(vo);
        return vo;
    }

    private void loadBrandImages(AdminBrandConfigVO vo) {
        try {
            RightHandConfig query = new RightHandConfig();
            query.setCategory(CATEGORY);
            List<RightHandConfig> list = rightHandConfigService.selectRightHandConfigList(query);
            if (CollectionUtil.isEmpty(list)) {
                return;
            }
            String legacyLoginLogo = "";
            String legacySidebarLogo = "";
            for (RightHandConfig item : list) {
                if (Objects.isNull(item) || StrUtil.isBlank(item.getConfigName())) {
                    continue;
                }
                String value = StrUtil.trimToEmpty(item.getConfigValue());
                if (StrUtil.isBlank(value)) {
                    continue;
                }
                if (Objects.equals(KEY_PLATFORM_LOGO, item.getConfigName())) {
                    vo.setPlatformLogoUrl(value);
                } else if (Objects.equals(LEGACY_KEY_LOGIN_LOGO, item.getConfigName())) {
                    legacyLoginLogo = value;
                } else if (Objects.equals(LEGACY_KEY_SIDEBAR_LOGO, item.getConfigName())) {
                    legacySidebarLogo = value;
                } else if (Objects.equals(KEY_FAVICON, item.getConfigName())) {
                    vo.setFaviconUrl(value);
                }
            }
            if (StrUtil.isBlank(vo.getPlatformLogoUrl())) {
                vo.setPlatformLogoUrl(StrUtil.isNotBlank(legacyLoginLogo) ? legacyLoginLogo : legacySidebarLogo);
            }
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.platform.service.impl.admin_brand_config_service_impl.1"), e);
        }
    }

    private void loadSiteName(AdminBrandConfigVO vo) {
        try {
            String siteName = StrUtil.trimToEmpty(rightHandConfigService.getConfigValue(BASIC_CATEGORY, KEY_SITE_NAME));
            if (StrUtil.isNotBlank(siteName)) {
                vo.setSiteName(siteName);
            }
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.platform.service.impl.admin_brand_config_service_impl.2"), e);
        }
    }
}
