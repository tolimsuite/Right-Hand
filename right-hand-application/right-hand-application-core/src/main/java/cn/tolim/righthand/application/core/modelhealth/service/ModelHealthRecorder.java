package cn.tolim.righthand.application.core.modelhealth.service;

public interface ModelHealthRecorder {

    void recordSuccess(String modelCode, String mediaType, Long latencyMs);

    void recordFailure(String modelCode, String mediaType, String errorMessage);
}
