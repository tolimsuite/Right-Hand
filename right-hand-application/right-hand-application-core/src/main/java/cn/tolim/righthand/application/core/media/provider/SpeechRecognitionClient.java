package cn.tolim.righthand.application.core.media.provider;

import cn.tolim.righthand.application.core.media.dto.SpeechRecognitionResult;

public interface SpeechRecognitionClient {

    String providerCode();

    boolean isEnabled();

    SpeechRecognitionResult recognize(String mediaUrl);

    default SpeechRecognitionResult recognize(String mediaUrl, Runnable heartbeatCallback) {
        if (heartbeatCallback != null) {
            heartbeatCallback.run();
        }
        return recognize(mediaUrl);
    }
}
