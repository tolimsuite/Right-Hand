package com.righthand.compute.service;

import com.righthand.compute.domain.ComputeNodeHealthStatus;
import com.righthand.compute.domain.ComputeNodeState;
import com.righthand.compute.infrastructure.persistence.ComputeNodeEntity;
import com.righthand.compute.infrastructure.persistence.ComputeNodeRepository;
import com.righthand.compute.infrastructure.persistence.SceneAssistantSettingEntity;
import com.righthand.compute.infrastructure.persistence.SceneAssistantSettingRepository;
import com.righthand.compute.infrastructure.persistence.SceneAssistantUserSettingEntity;
import com.righthand.compute.infrastructure.persistence.SceneAssistantUserSettingRepository;
import com.righthand.support.error.ConflictException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SceneAssistantSettingsService {
    static final String GLOBAL_SCOPE = "GLOBAL";

    private final SceneAssistantSettingRepository settingRepository;
    private final SceneAssistantUserSettingRepository userSettingRepository;
    private final ComputeNodeRepository nodeRepository;
    private final Clock clock;

    public SceneAssistantSettingsService(
            SceneAssistantSettingRepository settingRepository,
            SceneAssistantUserSettingRepository userSettingRepository,
            ComputeNodeRepository nodeRepository,
            Clock clock) {
        this.settingRepository = settingRepository;
        this.userSettingRepository = userSettingRepository;
        this.nodeRepository = nodeRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public SceneAssistantSettingsView getGlobalSetting() {
        SceneAssistantSettingEntity setting = settingRepository.findBySettingScope(GLOBAL_SCOPE).orElse(null);
        if (setting == null) {
            return new SceneAssistantSettingsView(false, null, countEligibleNodes(null), null, null);
        }
        return new SceneAssistantSettingsView(
                setting.isEnabled(),
                setting.getPoolCode(),
                countEligibleNodes(setting.getPoolCode()),
                setting.getUpdatedByUserId(),
                setting.getUpdatedAt());
    }

    @Transactional
    public SceneAssistantSettingsView updateGlobalSetting(boolean enabled, String poolCode, long actorUserId) {
        String normalizedPool = poolCode == null || poolCode.isBlank()
                ? null
                : ComputeNodeRules.requireToken(poolCode.strip(), "poolCode");
        long eligibleNodeCount = countEligibleNodes(normalizedPool);
        if (enabled && eligibleNodeCount == 0) {
            throw new ConflictException(
                    "COMPUTE_SCENE_ASSISTANT_UNAVAILABLE",
                    "Scene assistant requires an active online compute node that supports scene_assistant tasks.");
        }
        Instant now = clock.instant();
        SceneAssistantSettingEntity setting = settingRepository.findBySettingScope(GLOBAL_SCOPE).orElse(null);
        if (setting == null) {
            setting = new SceneAssistantSettingEntity(
                    GLOBAL_SCOPE, enabled, normalizedPool, actorUserId, now);
        } else {
            setting.update(enabled, normalizedPool, actorUserId, now);
        }
        settingRepository.save(setting);
        return new SceneAssistantSettingsView(
                setting.isEnabled(), setting.getPoolCode(), eligibleNodeCount, setting.getUpdatedByUserId(), setting.getUpdatedAt());
    }

    @Transactional(readOnly = true)
    public SceneAssistantUserSettingView getUserSetting(long userId) {
        return userSettingRepository.findByUserId(userId)
                .map(setting -> new SceneAssistantUserSettingView(setting.isEnabled(), setting.getUpdatedAt()))
                .orElseGet(() -> new SceneAssistantUserSettingView(true, null));
    }

    @Transactional
    public SceneAssistantUserSettingView updateUserSetting(long userId, boolean enabled) {
        Instant now = clock.instant();
        SceneAssistantUserSettingEntity setting = userSettingRepository.findByUserId(userId).orElse(null);
        if (setting == null) {
            setting = new SceneAssistantUserSettingEntity(userId, enabled, now);
        } else {
            setting.update(enabled, now);
        }
        userSettingRepository.save(setting);
        return new SceneAssistantUserSettingView(setting.isEnabled(), setting.getUpdatedAt());
    }

    @Transactional(readOnly = true)
    public SceneAssistantAvailabilityView availability(long userId) {
        SceneAssistantSettingEntity setting = settingRepository.findBySettingScope(GLOBAL_SCOPE).orElse(null);
        boolean globalEnabled = setting != null && setting.isEnabled();
        String poolCode = setting == null ? null : setting.getPoolCode();
        boolean userEnabled = userSettingRepository.findByUserId(userId)
                .map(SceneAssistantUserSettingEntity::isEnabled)
                .orElse(true);
        long eligibleNodeCount = countEligibleNodes(poolCode);
        String reason = null;
        if (!globalEnabled) {
            reason = "SCENE_ASSISTANT_DISABLED";
        } else if (!userEnabled) {
            reason = "SCENE_ASSISTANT_USER_DISABLED";
        } else if (eligibleNodeCount == 0) {
            reason = "SCENE_ASSISTANT_NO_ELIGIBLE_NODE";
        }
        return new SceneAssistantAvailabilityView(
                reason == null, globalEnabled, userEnabled, poolCode, eligibleNodeCount, reason);
    }

    private long countEligibleNodes(String poolCode) {
        List<ComputeNodeEntity> activeNodes = nodeRepository
                .findByStateAndDeletedAtIsNullOrderByIdAsc(ComputeNodeState.ACTIVE);
        return activeNodes.stream()
                .filter(node -> node.getHealthStatus() == ComputeNodeHealthStatus.ONLINE)
                .filter(node -> poolCode == null || poolCode.equals(node.getPoolCode()))
                .filter(node -> ComputeNodeRules.splitTokens(node.getTaskKinds())
                        .contains(ComputeNodeRules.SCENE_ASSISTANT_TASK_KIND))
                .count();
    }
}
