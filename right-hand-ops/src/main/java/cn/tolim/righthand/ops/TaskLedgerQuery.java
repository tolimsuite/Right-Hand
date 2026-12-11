package cn.tolim.righthand.ops;

import cn.tolim.righthand.communal.id.Id;

import java.util.Optional;

public interface TaskLedgerQuery {

    Optional<TaskLedger> findTaskLedger(Id taskId);
}
