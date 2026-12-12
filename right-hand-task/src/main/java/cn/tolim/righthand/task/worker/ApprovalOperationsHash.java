package cn.tolim.righthand.task.worker;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.Operation;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

public final class ApprovalOperationsHash {

    private ApprovalOperationsHash() {
    }

    public static String of(List<Operation> operations) {
        Validate.notNull(operations, "operations");
        List<String> lines = new ArrayList<>(operations.size());
        for (Operation operation : operations) {
            lines.add(operation.operationId().value() + '|' + operation.type() + '|'
                    + operation.idempotencyKey().value() + '|' + operation.canvasVersion());
        }
        // Sorting the canonical lines keeps the hash independent of the batch order the agent returned.
        lines.sort(null);
        return sha256(String.join("\n", lines));
    }

    private static String sha256(String canonical) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }
}
