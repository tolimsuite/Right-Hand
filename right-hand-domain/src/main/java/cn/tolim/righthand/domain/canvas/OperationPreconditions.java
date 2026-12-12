package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

import java.util.List;

public record OperationPreconditions(String snapshotHash, List<FieldPrecondition> fields) {

    public OperationPreconditions {
        Validate.isTrue(snapshotHash == null || !snapshotHash.isBlank(),
                CommunalErrorCode.INVALID_ARGUMENT, "snapshotHash");
        fields = fields == null ? null : List.copyOf(fields);
        Validate.isTrue(fields == null || !fields.isEmpty(),
                CommunalErrorCode.INVALID_ARGUMENT, "fields");
        Validate.isTrue(snapshotHash != null || fields != null,
                CommunalErrorCode.INVALID_ARGUMENT, "preconditions");
    }
}
