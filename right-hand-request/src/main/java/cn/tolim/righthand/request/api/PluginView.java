package cn.tolim.righthand.request.api;

public record PluginView(String name, String version, String sha256, boolean enabled) {
}
