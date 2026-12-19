package cn.tolim.righthand.application.core.media.service;

import cn.tolim.righthand.application.core.media.dto.ViduCallbackContext;

public interface ViduCallbackService {

    void handleViduCallback(String rawBody, ViduCallbackContext context);
}
