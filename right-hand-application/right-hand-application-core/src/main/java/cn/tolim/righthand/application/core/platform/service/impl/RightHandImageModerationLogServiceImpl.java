package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandImageModerationLog;
import cn.tolim.righthand.application.core.platform.mapper.RightHandImageModerationLogMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandImageModerationLogService;
import cn.tolim.righthand.communal.moderation.ModerationDecision;
import cn.tolim.righthand.communal.moderation.config.ImageModerationConfigManager;
import cn.tolim.righthand.communal.moderation.properties.ImageModerationProperties;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class RightHandImageModerationLogServiceImpl implements IRightHandImageModerationLogService {
    private static final String SYSTEM_OPERATOR = "system";

    private static final int DEFAULT_RETENTION_DAYS = 90;

    private static final int CLEAN_BATCH_SIZE = 1000;

    private final RightHandImageModerationLogMapper rightHandImageModerationLogMapper;

    private final ImageModerationConfigManager imageModerationConfigManager;

    @Override
    public void record(RightHandImageModerationLog log) {
        if (Objects.isNull(log)) {
            return;
        }

        try {
            if (!shouldRecord(log.getStatus())) {
                return;
            }

            log.setCreateTime(new Date());
            log.setCreateBy(currentOperator());

            rightHandImageModerationLogMapper.insert(log);
        } catch (Exception e) {
            RightHandImageModerationLogServiceImpl.log.error(
                    Messages.get(
                            "log.application_core.platform.service.impl.right_hand_image_moderation_log_service_impl.1",
                            log.getStatus(),
                            log.getUserId(),
                            e.getMessage()),
                    e);
        }
    }

    @Override
    public int cleanExpired() {
        ImageModerationProperties props = imageModerationConfigManager.getProperties();
        int days = (Objects.isNull(props) || props.getLogRetentionDays() <= 0)
                ? DEFAULT_RETENTION_DAYS
                : props.getLogRetentionDays();
        Date threshold = new Date(System.currentTimeMillis() - (long) days * 24L * 60L * 60L * 1000L);

        int total = 0;
        try {
            while (true) {
                List<RightHandImageModerationLog> batch =
                        rightHandImageModerationLogMapper.selectList(Wrappers.<RightHandImageModerationLog>lambdaQuery()
                                .select(RightHandImageModerationLog::getId)
                                .lt(RightHandImageModerationLog::getCreateTime, threshold)
                                .last("LIMIT " + CLEAN_BATCH_SIZE));
                if (CollectionUtil.isEmpty(batch)) {
                    break;
                }
                List<Long> ids =
                        batch.stream().map(RightHandImageModerationLog::getId).collect(Collectors.toList());
                rightHandImageModerationLogMapper.deleteByIds(ids);
                total += ids.size();
                if (ids.size() < CLEAN_BATCH_SIZE) {
                    break;
                }
            }
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.platform.service.impl.right_hand_image_moderation_log_service_impl.2",
                            days,
                            total),
                    e);
        }
        return total;
    }

    private boolean shouldRecord(String status) {
        if (StrUtil.equalsAnyIgnoreCase(
                status,
                ModerationDecision.BLOCK.name(),
                ModerationDecision.REVIEW.name(),
                ModerationDecision.ERROR.name())) {
            return true;
        }
        if (StrUtil.equalsIgnoreCase(status, ModerationDecision.PASS.name())) {
            ImageModerationProperties props = imageModerationConfigManager.getProperties();
            return Objects.nonNull(props) && props.isLogPassed();
        }
        return false;
    }

    private String currentOperator() {
        try {
            String username = SecurityUtils.getUsername();
            return StrUtil.isBlank(username) ? SYSTEM_OPERATOR : username;
        } catch (Exception e) {
            return SYSTEM_OPERATOR;
        }
    }
}
