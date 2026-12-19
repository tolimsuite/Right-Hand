package cn.tolim.righthand.application.core.compose.service;

public interface ComposeUrlNormalizer {

    String normalizeAndValidate(String rawUrl, String materialLabel);
}
