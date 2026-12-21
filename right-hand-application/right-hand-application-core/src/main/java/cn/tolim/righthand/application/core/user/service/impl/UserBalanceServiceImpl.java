package cn.tolim.righthand.application.core.user.service.impl;

import cn.tolim.righthand.application.core.platform.domain.RightHandUserProfile;
import cn.tolim.righthand.application.core.platform.service.IRightHandUserProfileService;
import cn.tolim.righthand.application.core.user.service.IUserBalanceService;
import cn.tolim.righthand.application.core.user.vo.UserBalanceVO;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import jakarta.annotation.Resource;
import java.math.BigDecimal;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class UserBalanceServiceImpl implements IUserBalanceService {

    @Resource
    private IRightHandUserProfileService rightHandUserProfileService;

    @Override
    public UserBalanceVO getBalance(Long userId) {
        if (Objects.isNull(userId)) {
            log.error(Messages.get("log.application_core.user.service.impl.user_balance_service_impl.1"));
            throw new ServiceException(
                    Messages.get("error.application_core.user.service.impl.user_balance_service_impl.1"));
        }

        RightHandUserProfile profile = rightHandUserProfileService.getAccountBalanceByUserId(userId);
        if (Objects.isNull(profile)) {
            log.info(Messages.get("log.application_core.user.service.impl.user_balance_service_impl.2", userId));
            return buildZeroBalance();
        }

        return UserBalanceVO.builder()
                .balance(defaultZero(profile.getBalance()))
                .frozenBalance(defaultZero(profile.getFrozenBalance()))
                .totalConsumption(defaultZero(profile.getTotalConsumption()))
                .build();
    }

    private UserBalanceVO buildZeroBalance() {
        return UserBalanceVO.builder()
                .balance(BigDecimal.ZERO)
                .frozenBalance(BigDecimal.ZERO)
                .totalConsumption(BigDecimal.ZERO)
                .build();
    }

    private BigDecimal defaultZero(BigDecimal amount) {
        return Objects.isNull(amount) ? BigDecimal.ZERO : amount;
    }
}
