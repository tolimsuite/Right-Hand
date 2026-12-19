package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandBalanceLog;
import cn.tolim.righthand.application.core.platform.domain.dto.BalanceConsumeAggDTO;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandBalanceLogService extends IService<RightHandBalanceLog> {
    List<BalanceConsumeAggDTO> selectUserConsumeAgg(Long userId);

    public RightHandBalanceLog selectRightHandBalanceLogById(Long id);

    public List<RightHandBalanceLog> selectRightHandBalanceLogList(RightHandBalanceLog rightHandBalanceLog);

    public int insertRightHandBalanceLog(RightHandBalanceLog rightHandBalanceLog);

    public int updateRightHandBalanceLog(RightHandBalanceLog rightHandBalanceLog);

    public int deleteRightHandBalanceLogByIds(Long[] ids);

    public int deleteRightHandBalanceLogById(Long id);
}
