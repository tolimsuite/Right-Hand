package cn.tolim.righthand.application.core.platform.mapper;

import cn.tolim.righthand.application.core.platform.domain.RightHandDiagnosticDelivery;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.Date;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface RightHandDiagnosticDeliveryMapper extends BaseMapper<RightHandDiagnosticDelivery> {
    @Delete(
            "DELETE d FROM right_hand_diagnostic_delivery d LEFT JOIN right_hand_diagnostic_event e ON e.event_id=d.event_id WHERE d.create_time <= #{cutoff} OR e.create_time <= #{cutoff} OR e.event_id IS NULL")
    int deleteExpiredOrOrphan(@Param("cutoff") Date cutoff);
}
