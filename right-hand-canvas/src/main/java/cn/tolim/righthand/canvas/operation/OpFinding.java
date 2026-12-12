// Ported from open-ai-canvas (MIT), backend/internal/app/cloud_agent_preflight.go
package cn.tolim.righthand.canvas.operation;

import cn.tolim.righthand.communal.validation.Validate;

public record OpFinding(String operationId, Status status, String detail) {

    public enum Status {
        OK, PRECONDITION_FAILED, UNKNOWN_TYPE, INVALID
    }

    public OpFinding {
        Validate.notBlank(operationId, "operationId");
        Validate.notNull(status, "status");
    }
}
