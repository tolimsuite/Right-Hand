package cn.tolim.righthand.application.core.media.service;

import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.ApiErrorDetails;
import java.util.List;

public enum MediaPreparationErrorCode {
    MODEL_REQUIRED,
    MODEL_UNAVAILABLE,
    MODEL_CAPABILITY_INVALID,
    MODEL_PARAMETERS_INVALID,
    MEDIA_INPUTS_INVALID,
    MEDIA_INPUT_METADATA_REQUIRED,
    QUOTE_UNAVAILABLE,
    QUOTE_SNAPSHOT_INVALID;

    public ServiceException reject(String message) {
        return new ServiceException(message).setDetailMessage(name());
    }

    public static ServiceException imageMetadataRequired(String field, List<String> resourceIds) {
        ApiErrorDetails details = new ApiErrorDetails();
        details.setErrorCode(MEDIA_INPUT_METADATA_REQUIRED.name());
        details.setField(field);
        details.setReason(Messages.get("error.application_core.media.service.media_preparation_error_code.2"));
        details.setRetryable(true);
        details.setResourceIds(resourceIds);
        return new ServiceException(
                        Messages.get("error.application_core.media.service.media_preparation_error_code.1"), 422)
                .setClientErrorData(details)
                .setDetailMessage(MEDIA_INPUT_METADATA_REQUIRED.name());
    }

    public static MediaPreparationErrorCode read(String code) {
        if (code == null || code.isBlank()) return null;
        try {
            return valueOf(code.trim());
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
