package cn.tolim.righthand.application.core.media.service;

public interface ManagedTextImageResolver {
    boolean supports(String reference);

    Image resolve(Long actor, String reference);

    record Image(byte[] bytes, String mimeType, int width, int height) {}
}
