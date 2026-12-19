package cn.tolim.righthand.application.core.platform.mapper;

import cn.tolim.righthand.application.core.platform.domain.ProviderBalanceConfig;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;

public interface ProviderBalanceConfigMapper extends BaseMapper<ProviderBalanceConfig> {
    @Insert("""
            INSERT INTO right_hand_provider_balance_config
                (provider_id, notification_enabled, error_rule_enabled, create_by, create_time, update_by, update_time)
            VALUES (#{providerId}, #{enabled}, 1, #{operator}, NOW(), #{operator}, NOW())
            ON CONFLICT (provider_id) DO UPDATE SET notification_enabled = #{enabled}, update_by = #{operator}, update_time = NOW()
            """)
    void setNotificationEnabled(
            @Param("providerId") Long providerId, @Param("enabled") int enabled, @Param("operator") String operator);
}
