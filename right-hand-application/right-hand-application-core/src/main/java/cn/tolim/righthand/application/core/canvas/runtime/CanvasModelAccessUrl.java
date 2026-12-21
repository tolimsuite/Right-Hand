package cn.tolim.righthand.application.core.canvas.runtime;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.canvas.publication.runtime.CanvasPublicationResourceUrl;
import cn.tolim.righthand.communal.integration.oss.core.OssTemplate;
import cn.tolim.righthand.communal.utils.spring.SpringUtils;
import java.util.Set;

public final class CanvasModelAccessUrl {
    private CanvasModelAccessUrl() {}

    public static String resolve(Long id, String storage, String mediaType) {
        String value = CanvasPublicationResourceUrl.resolve(id, storage);
        if (value == null
                || mediaType == null
                || value.startsWith(API_PATH + "/user/canvas/publication/")
                || !Set.of("MODEL", "MODEL_DEP", "SCENE_PACKAGE").contains(mediaType)) return value;
        return SpringUtils.getBean(OssTemplate.class).getSignedUrl(value, 900);
    }
}
