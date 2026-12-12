package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.domain.usage.UsageSummary;

import java.math.BigDecimal;

public record UsageSummaryView(long tasks, long succeeded, long failed, long cancelled, long retrying,
                               long mediaTasks, String creditsReserved, String creditsSettled,
                               String creditsReleased) {

    public static UsageSummaryView of(UsageSummary summary) {
        return new UsageSummaryView(summary.tasks(), summary.succeeded(), summary.failed(), summary.cancelled(),
                summary.retrying(), summary.mediaTasks(), minorToWire(summary.creditsReservedMinor()),
                minorToWire(summary.creditsSettledMinor()), minorToWire(summary.creditsReleasedMinor()));
    }

    private static String minorToWire(long minor) {
        return BigDecimal.valueOf(minor).movePointLeft(Money.SCALE).toPlainString();
    }
}
