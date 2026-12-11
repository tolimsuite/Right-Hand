package cn.tolim.righthand.plugin;

import cn.tolim.righthand.communal.error.ErrorCode;
import cn.tolim.righthand.communal.error.ErrorCodeDomain;
import cn.tolim.righthand.communal.error.HttpStatus;

public enum PluginErrorCode implements ErrorCode {

    NO_GATEWAY(4000, HttpStatus.SERVICE_UNAVAILABLE, "plugin.no_gateway", false),
    NO_CAPABLE_MODEL(4001, HttpStatus.UNPROCESSABLE_ENTITY, "plugin.no_capable_model", false),
    MODEL_NOT_FOUND(4002, HttpStatus.UNPROCESSABLE_ENTITY, "plugin.model_not_found", false),
    INVALID_OPTION(4003, HttpStatus.BAD_REQUEST, "plugin.invalid_option", false),
    PLANNING_FAILED(4004, HttpStatus.INTERNAL_SERVER_ERROR, "plugin.planning_failed", false),
    PROVIDER_FAILED(4005, HttpStatus.BAD_GATEWAY, "plugin.provider_failed", false),
    MEDIA_PROCESSING_FAILED(4006, HttpStatus.INTERNAL_SERVER_ERROR, "plugin.media_processing_failed", false),
    LLM_CLIENT_NOT_CONFIGURED(4007, HttpStatus.SERVICE_UNAVAILABLE, "plugin.llm_client_not_configured", false);

    private final int number;
    private final HttpStatus httpStatus;
    private final String messageKey;
    private final boolean deprecated;

    PluginErrorCode(int number, HttpStatus httpStatus, String messageKey, boolean deprecated) {
        this.number = number;
        this.httpStatus = httpStatus;
        this.messageKey = messageKey;
        this.deprecated = deprecated;
    }

    @Override
    public ErrorCodeDomain domain() {
        return ErrorCodeDomain.PLUGIN;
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
