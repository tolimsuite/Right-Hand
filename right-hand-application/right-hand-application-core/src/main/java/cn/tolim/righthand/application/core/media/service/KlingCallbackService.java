package cn.tolim.righthand.application.core.media.service;

import cn.tolim.righthand.application.core.media.dto.KlingCallbackContext;

public interface KlingCallbackService {
    KlingCallbackResult handleKlingCallback(String rawBody, KlingCallbackContext context);
}
