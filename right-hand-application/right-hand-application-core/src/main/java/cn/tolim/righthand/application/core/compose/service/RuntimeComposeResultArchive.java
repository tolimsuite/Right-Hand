package cn.tolim.righthand.application.core.compose.service;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetContext;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaResult;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaResultMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import java.util.Date;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class RuntimeComposeResultArchive {
    private final RightHandMediaResultMapper results;

    public void ensureManifest(RightHandMediaTask task) {
        if (task == null
                || !"COMPOSE".equals(task.getMediaType())
                || !BillingBudgetContext.isBudgetManagedBizTaskType(task.getBizTaskType())
                || !"SUCCEEDED".equals(task.getStatus())
                || StrUtil.isBlank(task.getOssUrl())) return;
        String stored = task.getOssUrl();
        if (task.getId() == null
                || task.getUserId() == null
                || !stored.startsWith("/")
                || stored.startsWith("//")
                || stored.contains("://")
                || stored.contains("..")
                || stored.contains("\\")
                || StrUtil.isBlank(task.getOriginUrl())) {
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.runtime_compose_result_archive.1"));
        }
        var manifest = results.selectList(new LambdaQueryWrapper<RightHandMediaResult>()
                .select(
                        RightHandMediaResult::getId,
                        RightHandMediaResult::getTaskId,
                        RightHandMediaResult::getResultIndex,
                        RightHandMediaResult::getMediaType,
                        RightHandMediaResult::getOriginUrl,
                        RightHandMediaResult::getOssUrl)
                .eq(RightHandMediaResult::getTaskId, task.getId())
                .last("LIMIT 2"));
        if (manifest == null || manifest.size() != 1)
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.runtime_compose_result_archive.2"));
        RightHandMediaResult result = manifest.get(0);
        if (result == null
                || result.getId() == null
                || !Objects.equals(result.getTaskId(), task.getId())
                || !Objects.equals(result.getResultIndex(), 0)
                || !"VIDEO".equals(result.getMediaType())
                || !Objects.equals(result.getOriginUrl(), task.getOriginUrl())
                || StrUtil.isNotBlank(result.getOssUrl()) && !stored.equals(result.getOssUrl())) {
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.runtime_compose_result_archive.3"));
        }
        if (stored.equals(result.getOssUrl())) return;
        var update = new LambdaUpdateWrapper<RightHandMediaResult>()
                .eq(RightHandMediaResult::getId, result.getId())
                .eq(RightHandMediaResult::getTaskId, task.getId())
                .eq(RightHandMediaResult::getMediaType, "VIDEO")
                .eq(RightHandMediaResult::getOriginUrl, task.getOriginUrl())
                .and(q -> q.isNull(RightHandMediaResult::getOssUrl).or().eq(RightHandMediaResult::getOssUrl, ""));
        update.set(RightHandMediaResult::getOssUrl, stored).set(RightHandMediaResult::getUpdateTime, new Date());
        results.update(null, update);
    }
}
