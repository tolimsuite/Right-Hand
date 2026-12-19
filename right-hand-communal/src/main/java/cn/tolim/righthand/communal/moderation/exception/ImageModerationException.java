package cn.tolim.righthand.communal.moderation.exception;

public class ImageModerationException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public ImageModerationException(String message) {
        super(message);
    }

    public ImageModerationException(String message, Throwable cause) {
        super(message, cause);
    }
}
