package cn.tolim.righthand.application.quartz.task;

import cn.tolim.righthand.application.core.providerbalance.service.ProviderBalanceService;
import cn.tolim.righthand.support.i18n.Messages;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

@Slf4j
@Component("providerBalanceTask")
@RequiredArgsConstructor
public class ProviderBalanceTask {
    private static final String LOCK_KEY = "provider_balance:task:lock";

    private final ProviderBalanceService providerBalanceService;
    private final RedissonClient redissonClient;

    public void tick() {
        RLock lock = redissonClient.getLock(LOCK_KEY);
        boolean acquired = false;
        try {
            acquired = lock.tryLock();
            if (!acquired) return;
            providerBalanceService.tick();
        } catch (Exception ex) {
            log.error(Messages.get("log.application_quartz.task.provider_balance_task.1"), ex);
        } finally {
            if (acquired && lock.isHeldByCurrentThread()) lock.unlock();
        }
    }
}
