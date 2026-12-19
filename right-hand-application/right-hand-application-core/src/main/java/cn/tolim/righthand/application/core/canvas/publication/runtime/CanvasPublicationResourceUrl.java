package cn.tolim.righthand.application.core.canvas.publication.runtime;

public final class CanvasPublicationResourceUrl {
    private CanvasPublicationResourceUrl() {}

    public static String resolve(Long resourceId, String storageUrl) {
        if (storageUrl != null && storageUrl.startsWith("publication-file:")) {
            if (resourceId == null) throw new IllegalArgumentException("私有快照文件缺少资源编号");
            return "/api/user/canvas/publication/resource/content?resourceId=" + resourceId;
        }
        return storageUrl;
    }
}
