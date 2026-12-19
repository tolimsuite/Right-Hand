package cn.tolim.righthand.application.core.platform.mapper;

import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTaskAnomaly;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface RightHandMediaTaskAnomalyMapper extends BaseMapper<RightHandMediaTaskAnomaly> {
    List<Long> selectUnobservedSubmissions(@Param("thresholdSeconds") int thresholdSeconds, @Param("limit") int limit);

    int insertSubmissionObservation(@Param("taskId") Long taskId, @Param("thresholdSeconds") int thresholdSeconds);

    List<Long> selectRecoveredSubmissions(@Param("limit") int limit);

    int insertObservation(RightHandMediaTaskAnomaly anomaly);

    List<Map<String, Object>> selectAdminRows(
            @Param("taskId") Long taskId,
            @Param("userId") Long userId,
            @Param("mediaType") String mediaType,
            @Param("anomalyType") String anomalyType,
            @Param("anomalyStatus") String anomalyStatus,
            @Param("detectedStartTime") Date detectedStartTime,
            @Param("detectedEndTime") Date detectedEndTime);

    Map<String, Object> selectAdminSummary();

    Map<String, Object> selectLatestActive();

    Map<String, Object> selectAdminRowById(@Param("id") Long id);
}
