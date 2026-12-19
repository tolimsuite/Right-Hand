package cn.tolim.righthand.application.core.media.service;

import cn.tolim.righthand.application.core.media.dto.MediaTaskAnomalyConfigRequest;
import cn.tolim.righthand.application.core.media.dto.MediaTaskAnomalyRequests;
import java.util.Map;

public interface MediaTaskAnomalyAdminService {
    Map<String, Object> summary();

    Map<String, Object> config();

    void updateConfig(MediaTaskAnomalyConfigRequest request, Long operatorId, String operator);

    Map<String, Object> list(
            Long taskId,
            Long userId,
            String mediaType,
            String anomalyType,
            String anomalyStatus,
            java.util.Date detectedStartTime,
            java.util.Date detectedEndTime,
            int pageNum,
            int pageSize);

    Map<String, Object> detail(Long id);

    Map<String, Object> recheck(Long id, Long operatorId, String operator);

    Map<String, Object> recheckTask(
            Long taskId, MediaTaskAnomalyRequests.TaskRecheck request, Long operatorId, String operator);

    void continueWait(Long id, MediaTaskAnomalyRequests.ContinueWait request, Long operatorId, String operator);

    Map<String, Object> confirmFailure(
            Long id, MediaTaskAnomalyRequests.ConfirmFailure request, Long operatorId, String operator);
}
