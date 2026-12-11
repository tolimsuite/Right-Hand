package cn.tolim.righthand.ops;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

public record TaskLedger(Id taskId, Id ledgerId, long amountMinor, String currency, LedgerState state) {

    public TaskLedger {
        Validate.notNull(taskId, "taskId");
        Validate.notNull(ledgerId, "ledgerId");
        Validate.range(amountMinor, "amountMinor", 0, Long.MAX_VALUE);
        Validate.notBlank(currency, "currency");
        Validate.notNull(state, "state");
    }
}
