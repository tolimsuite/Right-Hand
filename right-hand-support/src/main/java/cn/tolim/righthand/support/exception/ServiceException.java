package cn.tolim.righthand.support.exception;

import cn.tolim.righthand.support.result.ApiErrorDetails;

public final class ServiceException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    private Integer code;

    private String message;

    private String detailMessage;

    private String taskErrorJson;

    private ApiErrorDetails clientErrorData;

    public ServiceException() {}

    public ServiceException(String message) {
        this.message = message;
    }

    public ServiceException(String message, Integer code) {
        this.message = message;
        this.code = code;
    }

    public ApiErrorDetails getClientErrorData() {
        return clientErrorData;
    }

    public ServiceException setClientErrorData(ApiErrorDetails clientErrorData) {
        this.clientErrorData = clientErrorData;
        return this;
    }

    public String getTaskErrorJson() {
        return taskErrorJson;
    }

    public ServiceException setTaskErrorJson(String taskErrorJson) {
        this.taskErrorJson = taskErrorJson;
        return this;
    }

    public String getDetailMessage() {
        return detailMessage;
    }

    @Override
    public String getMessage() {
        return message;
    }

    public Integer getCode() {
        return code;
    }

    public ServiceException setMessage(String message) {
        this.message = message;
        return this;
    }

    public ServiceException setDetailMessage(String detailMessage) {
        this.detailMessage = detailMessage;
        return this;
    }
}
