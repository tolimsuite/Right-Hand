package cn.tolim.righthand.application.core.tokendance.provider.common;

import java.io.IOException;
import java.io.InputStream;

@FunctionalInterface
public interface TokenDanceStreamHandler {
    void accept(InputStream stream, int statusCode, String contentType, String recoveryAction) throws IOException;
}
