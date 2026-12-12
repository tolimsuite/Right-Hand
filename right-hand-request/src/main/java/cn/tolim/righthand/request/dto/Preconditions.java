package cn.tolim.righthand.request.dto;

import java.util.List;

public record Preconditions(String snapshotHash, List<FieldPrecondition> fields) {
}
