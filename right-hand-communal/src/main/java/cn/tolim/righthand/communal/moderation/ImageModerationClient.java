package cn.tolim.righthand.communal.moderation;

public interface ImageModerationClient {
    ModerationResult moderate(ModerationRequest req);

    boolean enabled();
}
