package cn.tolim.righthand.application.core.compose.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.billing.enums.BillingConstants;
import cn.tolim.righthand.application.core.billing.service.IAccountUpdateService;
import cn.tolim.righthand.application.core.compose.config.MpsConfigManager;
import cn.tolim.righthand.application.core.compose.config.MpsProperties;
import cn.tolim.righthand.application.core.compose.domain.ComposeBillingSnapshot;
import cn.tolim.righthand.application.core.compose.service.ComposeBillingService;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ComposeBillingServiceImpl implements ComposeBillingService {

    private static final String BIZ_TYPE = "compose";

    private static final long SECONDS_PER_MINUTE = 60L;

    private static final String DEFAULT_RESOLUTION = "FHD";

    private static final Map<String, BigDecimal> DEFAULT_TIERS = buildDefaultTiers();

    private final MpsConfigManager mpsConfigManager;

    private final IAccountUpdateService accountUpdateService;

    @Override
    public ComposeBillingSnapshot quote(long estimatedSeconds, String resolution) {
        if (estimatedSeconds <= 0 || estimatedSeconds > 3600) {
            throw new cn.tolim.righthand.support.exception.ServiceException("合成时长必须在1至3600秒内");
        }
        ComposeBillingSnapshot snapshot = buildSnapshot(estimatedSeconds, resolution);
        if (snapshot.getFrozenCredits() == null
                || snapshot.getFrozenCredits().signum() < 0
                || snapshot.getCreditPerMinute() == null
                || snapshot.getCreditPerMinute().signum() < 0) {
            throw new cn.tolim.righthand.support.exception.ServiceException("合成计价配置无效");
        }
        return snapshot;
    }

    @Override
    public ComposeBillingSnapshot freeze(Long userId, long estimatedSeconds, String resolution, String traceId) {
        ComposeBillingSnapshot snapshot = buildSnapshot(estimatedSeconds, resolution);
        BigDecimal frozen = snapshot.getFrozenCredits();
        if (isZero(frozen)) {
            log.info(
                    "合成预冻结积分为0,跳过冻结, userId={}, traceId={}, seconds={}, resolution={}",
                    userId,
                    traceId,
                    estimatedSeconds,
                    snapshot.getResolution());
            return snapshot;
        }
        accountUpdateService.freeze(userId, frozen, traceId, BIZ_TYPE, "视频合成预冻结");
        log.info(
                "合成预冻结成功, userId={}, traceId={}, frozen={}, seconds={}, resolution={}",
                userId,
                traceId,
                frozen,
                estimatedSeconds,
                snapshot.getResolution());
        return snapshot;
    }

    @Override
    public void settle(Long userId, long actualSeconds, ComposeBillingSnapshot snapshot, String traceId) {
        if (Objects.isNull(snapshot)) {
            log.error("合成结算缺少计费快照, userId={}, traceId={}", userId, traceId);
            throw new RuntimeException("结算异常");
        }
        BigDecimal frozen = BillingConstants.normalizeAccountAmount(nullToZero(snapshot.getFrozenCredits()));
        BigDecimal actualCredits =
                BillingConstants.normalizeAccountAmount(computeCredits(actualSeconds, snapshot.getCreditPerMinute()));
        BigDecimal settleAmount = actualCredits.min(frozen);
        if (isZero(settleAmount)) {
            log.info("合成结算实扣为0,跳过结算, userId={}, traceId={}, actualSeconds={}", userId, traceId, actualSeconds);
        } else {
            accountUpdateService.settle(userId, settleAmount, traceId, BIZ_TYPE, "视频合成结算");
            log.info(
                    "合成结算成功, userId={}, traceId={}, settle={}, actualSeconds={}",
                    userId,
                    traceId,
                    settleAmount,
                    actualSeconds);
        }
        BigDecimal refundDiff = frozen.subtract(actualCredits);
        if (refundDiff.compareTo(BigDecimal.ZERO) > 0) {
            accountUpdateService.settleRefundFromFrozen(userId, refundDiff, traceId, BIZ_TYPE, "视频合成差额退款");
            log.info("合成结算差额退款, userId={}, traceId={}, refund={}", userId, traceId, refundDiff);
        }
        BigDecimal extra = actualCredits.subtract(frozen);
        if (extra.compareTo(BigDecimal.ZERO) > 0) {
            accountUpdateService.settleExtraCharge(userId, extra, traceId, BIZ_TYPE, "视频合成补扣");
            log.info("合成结算补扣, userId={}, traceId={}, extra={}", userId, traceId, extra);
        }
    }

    @Override
    public void refund(Long userId, ComposeBillingSnapshot snapshot, String traceId) {
        if (Objects.isNull(snapshot)) {
            log.error("合成退款缺少计费快照, userId={}, traceId={}", userId, traceId);
            throw new RuntimeException("退款异常");
        }
        BigDecimal frozen = BillingConstants.normalizeAccountAmount(nullToZero(snapshot.getFrozenCredits()));
        if (isZero(frozen)) {
            log.info("合成失败退款原冻结为0,跳过退款, userId={}, traceId={}", userId, traceId);
            return;
        }
        accountUpdateService.refund(userId, frozen, traceId, BIZ_TYPE, "视频合成失败退款");
        log.info("合成失败全额退款成功, userId={}, traceId={}, refund={}", userId, traceId, frozen);
    }

    private ComposeBillingSnapshot buildSnapshot(long estimatedSeconds, String resolution) {
        MpsProperties props = mpsConfigManager.getMpsProperties();
        String tier = StrUtil.isBlank(resolution)
                ? DEFAULT_RESOLUTION
                : resolution.trim().toUpperCase();
        BigDecimal unitPrice = resolveUnitPrice(tier);
        int creditRate = props.getCreditRate();
        BigDecimal profit = Objects.isNull(props.getProfitMultiplier()) ? BigDecimal.ONE : props.getProfitMultiplier();
        BigDecimal creditPerMinute =
                unitPrice.multiply(BigDecimal.valueOf(creditRate)).multiply(profit);
        BigDecimal frozen = BillingConstants.normalizeAccountAmount(computeCredits(estimatedSeconds, creditPerMinute));

        ComposeBillingSnapshot snapshot = new ComposeBillingSnapshot();
        snapshot.setResolution(tier);
        snapshot.setCodec(props.getCodec());
        snapshot.setUnitPriceYuan(unitPrice);
        snapshot.setCreditRate(creditRate);
        snapshot.setProfitMultiplier(profit);
        snapshot.setCreditPerMinute(creditPerMinute);
        snapshot.setEstimatedSeconds(estimatedSeconds);
        snapshot.setFrozenCredits(frozen);
        return snapshot;
    }

    public BigDecimal computeCredits(long seconds, BigDecimal creditPerMinute) {
        if (seconds <= 0 || isZero(creditPerMinute)) {
            return BigDecimal.ZERO;
        }
        long minutes = (seconds + SECONDS_PER_MINUTE - 1) / SECONDS_PER_MINUTE;
        return creditPerMinute.multiply(BigDecimal.valueOf(minutes));
    }

    public BigDecimal resolveUnitPrice(String tier) {
        Map<String, BigDecimal> configured = mpsConfigManager.getPricingTiers();
        if (Objects.nonNull(configured) && configured.containsKey(tier)) {
            return configured.get(tier);
        }
        if (DEFAULT_TIERS.containsKey(tier)) {
            return DEFAULT_TIERS.get(tier);
        }
        return DEFAULT_TIERS.get(DEFAULT_RESOLUTION);
    }

    private boolean isZero(BigDecimal value) {
        return Objects.isNull(value) || value.compareTo(BigDecimal.ZERO) == 0;
    }

    private BigDecimal nullToZero(BigDecimal value) {
        return Objects.isNull(value) ? BigDecimal.ZERO : value;
    }

    private static Map<String, BigDecimal> buildDefaultTiers() {
        Map<String, BigDecimal> tiers = new LinkedHashMap<>();
        tiers.put("SD", new BigDecimal("0.016"));
        tiers.put("HD", new BigDecimal("0.0325"));
        tiers.put("FHD", new BigDecimal("0.063"));
        tiers.put("2K", new BigDecimal("0.136"));
        tiers.put("4K", new BigDecimal("0.278"));
        return tiers;
    }
}
