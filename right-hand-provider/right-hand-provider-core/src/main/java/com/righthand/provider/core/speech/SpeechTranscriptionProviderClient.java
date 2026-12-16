package com.righthand.provider.core.speech;

public interface SpeechTranscriptionProviderClient {
    String protocol();

    SpeechTranscriptionResult transcribe(SpeechTranscriptionRequest request);
}
