package cn.tolim.righthand.application.core.platform.mapper;

import cn.tolim.righthand.application.core.platform.domain.ProviderCostLedger;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.math.BigDecimal;
import java.util.Date;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface ProviderCostLedgerMapper extends BaseMapper<ProviderCostLedger> {
    @Select("""
            SELECT SUM(balance_delta)
            FROM right_hand_provider_cost_ledger
            WHERE provider_id = #{providerId} AND occurred_at > #{since} AND currency = #{currency}
            """)
    BigDecimal sumBalanceDelta(
            @Param("providerId") Long providerId, @Param("currency") String currency, @Param("since") Date since);
}
