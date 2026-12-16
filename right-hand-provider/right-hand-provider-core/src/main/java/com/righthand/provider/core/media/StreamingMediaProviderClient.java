package com.righthand.provider.core.media;

import java.util.Map;

public interface StreamingMediaProviderClient {
    String protocol();

    MediaProviderResult stream(MediaProviderRequest request, MediaStreamListener listener);

    interface MediaStreamListener {
        void onAudioDelta(String audioDelta);

        default void onMetadata(Map<String, Object> metadata) {
        }
    }
}
