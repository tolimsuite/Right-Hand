package cn.tolim.righthand.ops;

import cn.tolim.righthand.communal.id.Id;

record LedgerEntry(Id ledgerId, long amountMinor, LedgerState state) {
}
