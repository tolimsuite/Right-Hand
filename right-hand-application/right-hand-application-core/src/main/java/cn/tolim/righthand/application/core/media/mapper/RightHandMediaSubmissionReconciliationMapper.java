package cn.tolim.righthand.application.core.media.mapper;

import cn.tolim.righthand.application.core.media.domain.RightHandMediaSubmissionReconciliation;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;

public interface RightHandMediaSubmissionReconciliationMapper
        extends BaseMapper<RightHandMediaSubmissionReconciliation> {
    RightHandMediaSubmissionReconciliation selectByTaskIdForUpdate(@Param("taskId") Long taskId);
}
