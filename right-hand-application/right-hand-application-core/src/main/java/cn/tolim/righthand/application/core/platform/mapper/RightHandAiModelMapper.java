package cn.tolim.righthand.application.core.platform.mapper;

import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface RightHandAiModelMapper extends BaseMapper<RightHandAiModel> {
    java.util.List<Long> selectManagementIds(
            @Param("providerId") Long providerId,
            @Param("type") String type,
            @Param("mode") String mode,
            @Param("input") String input,
            @Param("pool") String pool,
            @Param("keyword") String keyword);

    @Select("""
            SELECT m.id, m.provider_id, m.model_code
            FROM right_hand_ai_model m JOIN right_hand_ai_provider p ON p.id=m.provider_id
            WHERE p.provider_category='OFFICIAL' AND p.del_flag='0' AND m.del_flag='0'
              AND m.real_model_code=#{code} AND (CAST(#{modelId} AS BIGINT) IS NULL OR m.id<>CAST(#{modelId} AS BIGINT))
            ORDER BY m.id LIMIT 1
            """)
    RightHandAiModel selectOfficialIdentityConflict(@Param("code") String code, @Param("modelId") Long modelId);
}
