package cn.tolim.righthand.application.core.publish.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandUserProfile;
import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.application.core.platform.service.IRightHandPublishWhitelistService;
import cn.tolim.righthand.application.core.platform.service.IRightHandUserProfileService;
import cn.tolim.righthand.application.core.publish.service.IPublishPermissionService;
import cn.tolim.righthand.support.exception.ServiceException;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class PublishPermissionServiceImpl implements IPublishPermissionService {
    private static final String CONFIG_CATEGORY_BASIC = "basic";

    private static final String CONFIG_KEY_PUBLISH_ENABLED = "work_publish_enabled";

    private static final Integer USER_PUBLISH_DISABLED = 0;

    @Autowired
    private IRightHandConfigService rightHandConfigService;

    @Autowired
    private IRightHandUserProfileService rightHandUserProfileService;

    @Autowired
    private IRightHandPublishWhitelistService rightHandPublishWhitelistService;

    @Override
    public void assertCanPublish(Long userId) {
        if (Objects.isNull(userId)) {
            log.error("发布权限校验失败，用户ID为空");
            throw new ServiceException("用户信息异常");
        }
        if (isUserExplicitlyDisabled(userId)) {
            log.info("发布被拒绝，用户发布权限已被关闭: userId={}", userId);
            throw new ServiceException("发布权限已关闭");
        }
        if (rightHandPublishWhitelistService.existsByUserId(userId)) {
            return;
        }
        if (!isGlobalPublishEnabled()) {
            log.info("发布被拒绝，发布总开关已关闭: userId={}", userId);
            throw new ServiceException("发布功能未开放");
        }
    }

    private boolean isUserExplicitlyDisabled(Long userId) {
        RightHandUserProfile profile = rightHandUserProfileService.getByUserId(userId);
        return Objects.nonNull(profile) && Objects.equals(USER_PUBLISH_DISABLED, profile.getPublishEnabled());
    }

    private boolean isGlobalPublishEnabled() {
        try {
            String value = rightHandConfigService.getConfigValue(CONFIG_CATEGORY_BASIC, CONFIG_KEY_PUBLISH_ENABLED);
            if (StrUtil.isBlank(value)) {
                return true;
            }
            return Boolean.parseBoolean(value.trim());
        } catch (Exception ex) {
            log.error("读取发布总开关配置异常，按开启处理", ex);
            return true;
        }
    }
}
