package cn.tolim.righthand.application.core.step.service;

import cn.tolim.righthand.application.core.step.vo.StepStatusVO;

public interface ICreationStepService {

    StepStatusVO getStepStatus(Long projectId, Long episodeId, Long userId);

    void checkStepUnlocked(Long projectId, Long episodeId, Long userId, int requiredStep);

    void tryAdvanceStep(Long projectId, Long episodeId, Long userId, int completedStep);

    void tryAdvanceStepQuietly(Long projectId, Long episodeId, Long userId, int completedStep);
}
