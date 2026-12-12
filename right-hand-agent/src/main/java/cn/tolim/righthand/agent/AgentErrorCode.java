package cn.tolim.righthand.agent;

import cn.tolim.righthand.communal.error.ErrorCode;
import cn.tolim.righthand.communal.error.ErrorCodeDomain;
import cn.tolim.righthand.communal.error.HttpStatus;

public enum AgentErrorCode implements ErrorCode {

    INVALID_RESPONSE(5000, HttpStatus.BAD_GATEWAY, "agent.invalid_response", false),
    RUN_IN_PROGRESS(5001, HttpStatus.CONFLICT, "agent.run_in_progress", false),
    AGENT_UNAVAILABLE(5002, HttpStatus.SERVICE_UNAVAILABLE, "agent.unavailable", false),
    REQUEST_FAILED(5003, HttpStatus.BAD_GATEWAY, "agent.request_failed", false),
    CANCELLATION_REJECTED(5004, HttpStatus.CONFLICT, "agent.cancellation_rejected", false),
    AGENT_TOOL_APPROVAL_REQUIRED(5005, HttpStatus.CONFLICT, "agent.tool_approval_required", false),
    TOOL_APPROVAL_NOT_FOUND(5006, HttpStatus.NOT_FOUND, "agent.tool_approval_not_found", false),
    TOOL_APPROVAL_DECIDED(5007, HttpStatus.CONFLICT, "agent.tool_approval_decided", false);

    private final int number;
    private final HttpStatus httpStatus;
    private final String messageKey;
    private final boolean deprecated;

    AgentErrorCode(int number, HttpStatus httpStatus, String messageKey, boolean deprecated) {
        this.number = number;
        this.httpStatus = httpStatus;
        this.messageKey = messageKey;
        this.deprecated = deprecated;
    }

    @Override
    public ErrorCodeDomain domain() {
        return ErrorCodeDomain.AGENT;
    }

    @Override
    public int number() {
        return number;
    }

    @Override
    public String messageKey() {
        return messageKey;
    }

    @Override
    public HttpStatus httpStatus() {
        return httpStatus;
    }

    @Override
    public boolean deprecated() {
        return deprecated;
    }
}
