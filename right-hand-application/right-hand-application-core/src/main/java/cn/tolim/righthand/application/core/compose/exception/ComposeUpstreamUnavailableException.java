package cn.tolim.righthand.application.core.compose.exception;

public class ComposeUpstreamUnavailableException extends RuntimeException {
    public ComposeUpstreamUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }

    public ComposeUpstreamUnavailableException(String message) {
        super(message);
    }
}
