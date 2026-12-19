package cn.tolim.righthand.application.core.compose.service;

public interface ImsCallbackService {
    void handle(String jobId, String eventMessage, String userData);
}
