package cn.tolim.righthand.request.api;

import java.util.List;

public record Preconditions(String snapshotHash, List<FieldPrecondition> fields) {
}
