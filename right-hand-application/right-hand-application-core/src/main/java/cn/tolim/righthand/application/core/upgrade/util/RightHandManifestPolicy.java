package cn.tolim.righthand.application.core.upgrade.util;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.upgrade.dto.UpgradeManifest;
import java.net.URI;
import java.util.Locale;
import java.util.Objects;

/** RightHand 发布清单身份校验与旧版 AID Studio 更新源识别。 */
public final class RightHandManifestPolicy {

    private static final String RIGHT_HAND_PRODUCT = "righthand";

    private RightHandManifestPolicy() {}

    public static boolean isRightHandManifest(UpgradeManifest manifest) {
        return Objects.nonNull(manifest) && isRightHandProduct(manifest.getProduct());
    }

    /** 仅接受 RightHand 产品标识；上游 AID 等其他产品标识一律拒绝。 */
    public static boolean isRightHandProduct(String product) {
        if (StrUtil.isBlank(product)) {
            return false;
        }
        String normalized = product.trim()
                .toLowerCase(Locale.ROOT)
                .replace("-", "")
                .replace("_", "")
                .replace(" ", "");
        return RIGHT_HAND_PRODUCT.equals(normalized);
    }

    /** 识别历史默认源以及上游 AID Studio 的发布清单地址，用于在程序中忽略并提示迁移。 */
    public static boolean isLegacyAidStudioUrl(String url) {
        if (StrUtil.isBlank(url)) {
            return false;
        }
        try {
            URI uri = URI.create(url.trim());
            String host = StrUtil.nullToEmpty(uri.getHost()).toLowerCase(Locale.ROOT);
            String path = StrUtil.nullToEmpty(uri.getPath()).toLowerCase(Locale.ROOT);
            if (host.equals("aidstudio.com.cn") || host.endsWith(".aidstudio.com.cn")) {
                return true;
            }
            if (host.equals("gitee.com") || host.endsWith(".gitee.com")) {
                return isUpstreamRepositoryPath(path);
            }
            if (host.equals("github.com")
                    || host.endsWith(".github.com")
                    || host.equals("githubusercontent.com")
                    || host.endsWith(".githubusercontent.com")) {
                return isUpstreamRepositoryPath(path);
            }
            if (host.equals("atomgit.com") || host.endsWith(".atomgit.com")) {
                return isUpstreamRepositoryPath(path);
            }
            return host.isEmpty() && (path.startsWith("/aid/") || path.contains("/aid/release/"));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static boolean isUpstreamRepositoryPath(String path) {
        return path.contains("/gzxx-2025/aid-studio")
                || path.contains("/gzxx-2025/aid-server")
                || path.contains("/shijue-aid/aid-studio")
                || path.contains("/shijue-aid/aid-server");
    }
}
