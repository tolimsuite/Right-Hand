package cn.tolim.righthand.application.core.media.mapper;

import cn.tolim.righthand.application.core.media.domain.RightHandMediaSubmissionEvidence;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;

public interface RightHandMediaSubmissionEvidenceMapper extends BaseMapper<RightHandMediaSubmissionEvidence> {
    RightHandMediaSubmissionEvidence selectLatestByTaskId(@Param("taskId") Long taskId);
}
