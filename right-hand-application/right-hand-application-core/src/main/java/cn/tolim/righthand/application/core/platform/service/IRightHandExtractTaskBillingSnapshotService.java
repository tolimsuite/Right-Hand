package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTaskBillingSnapshot;
import com.baomidou.mybatisplus.spring.service.IService;

public interface IRightHandExtractTaskBillingSnapshotService extends IService<RightHandExtractTaskBillingSnapshot> {
    void saveOrUpdateSnapshot(RightHandExtractTask task, String snapshotStage, String snapshotJson);

    String getSnapshotJson(Long taskId, String snapshotStage);

    void deleteSnapshot(Long taskId, String snapshotStage);
}
