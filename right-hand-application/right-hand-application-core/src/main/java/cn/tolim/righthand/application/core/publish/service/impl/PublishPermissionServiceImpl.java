package cn.tolim.righthand.application.core.publish.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandUserProfile;
import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.application.core.platform.service.IRightHandPublishWhitelistService;
import cn.tolim.righthand.application.core.platform.service.IRightHandUserProfileService;
import cn.tolim.righthand.application.core.publish.service.IPublishPermissionService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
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
            log.error(Messages.get("log.application_core.publish.service.impl.publish_permission_service_impl.1"));
            throw new ServiceException(
                    Messages.get("error.application_core.publish.service.impl.publish_permission_service_impl.1"));
        }
        if (isUserExplicitlyDisabled(userId)) {
            log.info(Messages.get(
                    "log.application_core.publish.service.impl.publish_permission_service_impl.2", userId));
            throw new ServiceException(
                    Messages.get("error.application_core.publish.service.impl.publish_permission_service_impl.2"));
        }
        if (rightHandPublishWhitelistService.existsByUserId(userId)) {
            return;
        }
        if (!isGlobalPublishEnabled()) {
            log.info(Messages.get(
                    "log.application_core.publish.service.impl.publish_permission_service_impl.3", userId));
            throw new ServiceException(
                    Messages.get("error.application_core.publish.service.impl.publish_permission_service_impl.3"));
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
            log.error(Messages.get("log.application_core.publish.service.impl.publish_permission_service_impl.4"), ex);
            return true;
        }
    }
}
