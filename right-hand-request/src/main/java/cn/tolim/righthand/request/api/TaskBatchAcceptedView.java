package cn.tolim.righthand.request.api;

import java.util.List;

public record TaskBatchAcceptedView(int count, List<TaskAcceptedView> tasks) {
}
