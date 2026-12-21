package cn.tolim.righthand.application.core.media.dto;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.service.MediaPreparationErrorCode;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.Locale;
import java.util.Objects;
import lombok.Data;

@Data
public class AuthorizedImageAssetSnapshot {
    private Long resourceId;
    private String locator;
    private Long fileSize;
    private String mimeType;
    private Integer width;
    private Integer height;
    private String resourceIdentityDigest;

    public void requireValid(String expectedLocator, String label) {
        String name = StrUtil.blankToDefault(
                label, Messages.get("error.application_core.generation.service.generation_resource_resolver.31"));
        String normalizedMime = StrUtil.trimToEmpty(mimeType).toLowerCase(Locale.ROOT);
        if (resourceId == null
                || resourceId <= 0
                || StrUtil.isBlank(locator)
                || !Objects.equals(locator, expectedLocator)
                || fileSize == null
                || fileSize <= 0
                || width == null
                || width <= 0
                || height == null
                || height <= 0
                || !normalizedMime.startsWith("image/")
                || StrUtil.isBlank(resourceIdentityDigest)
                || !resourceIdentityDigest.matches("[0-9a-f]{64}")) {
            throw MediaPreparationErrorCode.MEDIA_INPUT_METADATA_REQUIRED.reject(
                    Messages.get("error.application_core.media.dto.authorized_image_asset_snapshot.1", name));
        }
    }
}
