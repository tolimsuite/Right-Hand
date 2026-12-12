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
    LLM_CLIENT_NOT_CONFIGURED(4007, HttpStatus.SERVICE_UNAVAILABLE, "plugin.llm_client_not_configured", false),
    PROTOCOL_NOT_FOUND(4008, HttpStatus.NOT_FOUND, "plugin.protocol_not_found", false),
    PROTOCOL_DUPLICATE(4009, HttpStatus.CONFLICT, "plugin.protocol_duplicate", false),
    PROTOCOL_STATE_CONFLICT(4010, HttpStatus.CONFLICT, "plugin.protocol_state_conflict", false),
    PACKAGE_NOT_FOUND(4011, HttpStatus.NOT_FOUND, "plugin.package_not_found", false),
    PACKAGE_VERSION_CONFLICT(4012, HttpStatus.CONFLICT, "plugin.package_version_conflict", false),
    PACKAGE_CHECKSUM_MISMATCH(4013, HttpStatus.UNPROCESSABLE_ENTITY, "plugin.package_checksum_mismatch", false),
    PACKAGE_ROLLBACK_UNAVAILABLE(4014, HttpStatus.CONFLICT, "plugin.package_rollback_unavailable", false),
    PACKAGE_IO_FAILED(4015, HttpStatus.INTERNAL_SERVER_ERROR, "plugin.package_io_failed", false),
    IMAGE_DERIVATIVE_MEDIA_UNSUPPORTED(4016, HttpStatus.UNPROCESSABLE_ENTITY,
            "plugin.image_derivative_media_unsupported", false),
    IMAGE_DERIVATIVE_SOURCE_TOO_LARGE(4017, HttpStatus.PAYLOAD_TOO_LARGE,
            "plugin.image_derivative_source_too_large", false),
    IMAGE_DERIVATIVE_INVALID_OPERATION(4018, HttpStatus.UNPROCESSABLE_ENTITY,
            "plugin.image_derivative_invalid_operation", false),
    IMAGE_DERIVATIVE_DECODE_FAILED(4019, HttpStatus.UNPROCESSABLE_ENTITY,
            "plugin.image_derivative_decode_failed", false),
    IMAGE_DERIVATIVE_ENCODE_FAILED(4020, HttpStatus.INTERNAL_SERVER_ERROR,
            "plugin.image_derivative_encode_failed", false),
    VIDEO_COMPOSITION_MEDIA_UNSUPPORTED(4021, HttpStatus.UNPROCESSABLE_ENTITY,
            "plugin.video_composition_media_unsupported", false),
    VIDEO_COMPOSITION_SOURCE_TOO_LARGE(4022, HttpStatus.PAYLOAD_TOO_LARGE,
            "plugin.video_composition_source_too_large", false),
    VIDEO_COMPOSITION_OUTPUT_TOO_LARGE(4023, HttpStatus.PAYLOAD_TOO_LARGE,
            "plugin.video_composition_output_too_large", false),
    VIDEO_COMPOSITION_PROCESS_FAILED(4024, HttpStatus.UNPROCESSABLE_ENTITY,
            "plugin.video_composition_process_failed", false),
    VIDEO_COMPOSITION_TIMEOUT(4025, HttpStatus.INTERNAL_SERVER_ERROR,
            "plugin.video_composition_timeout", false),
    VIDEO_COMPOSITION_EXECUTABLE_UNAVAILABLE(4026, HttpStatus.SERVICE_UNAVAILABLE,
            "plugin.video_composition_executable_unavailable", false),
    VIDEO_COMPOSITION_IO_FAILED(4027, HttpStatus.INTERNAL_SERVER_ERROR,
            "plugin.video_composition_io_failed", false),
    ASYNC_MEDIA_UNSUPPORTED(4028, HttpStatus.UNPROCESSABLE_ENTITY, "plugin.async_media_unsupported", false),
    ASYNC_CANCEL_UNSUPPORTED(4029, HttpStatus.SERVICE_UNAVAILABLE, "plugin.async_cancel_unsupported", false);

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
