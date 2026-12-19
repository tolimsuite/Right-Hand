package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandExtractTaskService extends IService<RightHandExtractTask> {
    public RightHandExtractTask selectRightHandExtractTaskById(Long id);

    public List<RightHandExtractTask> selectRightHandExtractTaskList(RightHandExtractTask rightHandExtractTask);

    public int insertRightHandExtractTask(RightHandExtractTask rightHandExtractTask);

    public int updateRightHandExtractTask(RightHandExtractTask rightHandExtractTask);

    public int deleteRightHandExtractTaskByIds(Long[] ids);

    public int deleteRightHandExtractTaskById(Long id);
}
