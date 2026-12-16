package com.righthand.provider.core.text;

import java.io.Closeable;

public interface StreamCancellationToken {
    StreamCancellationToken NONE = new StreamCancellationToken() {
        @Override
        public boolean isCancelled() {
            return false;
        }

        @Override
        public void onCancel(Closeable action) {
        }
    };

    boolean isCancelled();

    void onCancel(Closeable action);

    default void throwIfCancelled() {
        if (isCancelled()) {
            throw new TextProviderException(
                    "PROVIDER_STREAM_CANCELLED", "Text provider stream was cancelled.");
        }
    }
}
