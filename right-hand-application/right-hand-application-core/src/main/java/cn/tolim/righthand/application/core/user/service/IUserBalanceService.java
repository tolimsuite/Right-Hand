package cn.tolim.righthand.application.core.user.service;

import cn.tolim.righthand.application.core.user.vo.UserBalanceVO;

public interface IUserBalanceService {

    UserBalanceVO getBalance(Long userId);
}
