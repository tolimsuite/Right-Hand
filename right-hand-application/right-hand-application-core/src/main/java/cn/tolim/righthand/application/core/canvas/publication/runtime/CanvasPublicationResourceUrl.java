package cn.tolim.righthand.application.core.canvas.publication.runtime;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.support.i18n.Messages;

public final class CanvasPublicationResourceUrl {
    private CanvasPublicationResourceUrl() {}

    public static String resolve(Long resourceId, String storageUrl) {
        if (storageUrl != null && storageUrl.startsWith("publication-file:")) {
            if (resourceId == null)
                throw new IllegalArgumentException(Messages.get(
                        "error.application_core.canvas.publication.runtime.canvas_publication_resource_url.1"));
            return API_PATH + "/user/canvas/publication/resource/content?resourceId=" + resourceId;
        }
        return storageUrl;
    }
}
