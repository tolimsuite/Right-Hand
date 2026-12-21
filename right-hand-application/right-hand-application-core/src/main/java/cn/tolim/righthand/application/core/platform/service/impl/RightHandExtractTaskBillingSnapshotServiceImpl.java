package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTaskBillingSnapshot;
import cn.tolim.righthand.application.core.platform.mapper.RightHandExtractTaskBillingSnapshotMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskBillingSnapshotService;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Objects;
import org.springframework.stereotype.Service;

@Service
public class RightHandExtractTaskBillingSnapshotServiceImpl
        extends ServiceImpl<RightHandExtractTaskBillingSnapshotMapper, RightHandExtractTaskBillingSnapshot>
        implements IRightHandExtractTaskBillingSnapshotService {
    private static final String DEL_FLAG_NORMAL = "0";

    @Override
    public void saveOrUpdateSnapshot(RightHandExtractTask task, String snapshotStage, String snapshotJson) {
        if (Objects.isNull(task) || Objects.isNull(task.getId()) || StrUtil.isBlank(snapshotStage)) {
            throw new ServiceException(
                    Messages.get(
                            "error.application_core.platform.service.impl.right_hand_extract_task_billing_snapshot_service_impl.1"));
        }
        if (StrUtil.isBlank(snapshotJson)) {
            deleteSnapshot(task.getId(), snapshotStage);
            return;
        }

        RightHandExtractTaskBillingSnapshot existing = this.list(
                        Wrappers.<RightHandExtractTaskBillingSnapshot>lambdaQuery()
                                .select(RightHandExtractTaskBillingSnapshot::getId)
                                .eq(RightHandExtractTaskBillingSnapshot::getTaskId, task.getId())
                                .eq(RightHandExtractTaskBillingSnapshot::getSnapshotStage, snapshotStage)
                                .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);

        RightHandExtractTaskBillingSnapshot snapshot =
                Objects.nonNull(existing) ? existing : new RightHandExtractTaskBillingSnapshot();
        snapshot.setTaskId(task.getId());
        snapshot.setProjectId(task.getProjectId());
        snapshot.setEpisodeId(task.getEpisodeId());
        snapshot.setUserId(task.getUserId());
        snapshot.setTaskType(task.getTaskType());
        snapshot.setSnapshotStage(snapshotStage);
        snapshot.setSnapshotJson(snapshotJson);
        snapshot.setSnapshotSize(snapshotJson.length());
        snapshot.setSnapshotHash(sha256(snapshotJson));
        snapshot.setDelFlag(DEL_FLAG_NORMAL);
        snapshot.setUpdateTime(DateUtils.getNowDate());
        snapshot.setUpdateBy(String.valueOf(task.getUserId()));
        if (Objects.isNull(snapshot.getId())) {
            snapshot.setCreateTime(DateUtils.getNowDate());
            snapshot.setCreateBy(String.valueOf(task.getUserId()));
            this.save(snapshot);
        } else {
            this.updateById(snapshot);
        }
    }

    @Override
    public String getSnapshotJson(Long taskId, String snapshotStage) {
        if (Objects.isNull(taskId) || StrUtil.isBlank(snapshotStage)) {
            return null;
        }
        RightHandExtractTaskBillingSnapshot snapshot = this.list(
                        Wrappers.<RightHandExtractTaskBillingSnapshot>lambdaQuery()
                                .select(
                                        RightHandExtractTaskBillingSnapshot::getId,
                                        RightHandExtractTaskBillingSnapshot::getSnapshotJson)
                                .eq(RightHandExtractTaskBillingSnapshot::getTaskId, taskId)
                                .eq(RightHandExtractTaskBillingSnapshot::getSnapshotStage, snapshotStage)
                                .eq(RightHandExtractTaskBillingSnapshot::getDelFlag, DEL_FLAG_NORMAL)
                                .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        return Objects.isNull(snapshot) ? null : snapshot.getSnapshotJson();
    }

    @Override
    public void deleteSnapshot(Long taskId, String snapshotStage) {
        if (Objects.isNull(taskId) || StrUtil.isBlank(snapshotStage)) {
            return;
        }
        this.remove(Wrappers.<RightHandExtractTaskBillingSnapshot>lambdaQuery()
                .eq(RightHandExtractTaskBillingSnapshot::getTaskId, taskId)
                .eq(RightHandExtractTaskBillingSnapshot::getSnapshotStage, snapshotStage));
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                builder.append(String.format("%02x", b));
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new ServiceException(
                    Messages.get(
                            "error.application_core.platform.service.impl.right_hand_extract_task_billing_snapshot_service_impl.2"));
        }
    }
}
