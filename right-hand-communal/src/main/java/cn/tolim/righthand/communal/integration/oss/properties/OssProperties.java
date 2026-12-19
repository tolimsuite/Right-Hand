package cn.tolim.righthand.communal.integration.oss.properties;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.Data;

@Data
public class OssProperties {
    private static final String LOCAL_PROFILE_PATH = "/profile";

    private Boolean enabled = true;

    private String uploadMode = "local";

    private String endpoint;

    private String accessKeyId;

    private String accessKeySecret;

    private String bucketName;

    private String prefix;

    private String resourceAccessDomain;

    @Deprecated
    private String cdnDomain;

    private Integer modelSignedUrlExpireHours = 72;

    private String cosRegion;

    private String cosSecretId;

    private String cosSecretKey;

    private String cosBucketName;

    private String cosPrefix;

    private String cosCdnDomain;

    private String qiniuAccessKey;

    private String qiniuSecretKey;

    private String qiniuBucketName;

    private String qiniuPrefix;

    private String localDomain;

    private String imageUrlWhitelist;

    private Long maxFileSize = 5 * 1024 * 1024L;

    private String allowedExtensions = "jpg,jpeg,png,gif,bmp,webp";

    private Integer maxBatchCount = 3;

    private List<UploadTypeLimit> uploadTypeLimits = new ArrayList<>();

    @Data
    public static class UploadTypeLimit {
        private String name;

        private Set<String> extensions = new HashSet<>();

        private long maxSizeMb;

        private long maxBytes;
    }

    public String getEffectiveCdnDomain() {
        String commonDomain = Objects.isNull(resourceAccessDomain) || resourceAccessDomain.isBlank()
                ? (Objects.isNull(cdnDomain) ? "" : cdnDomain.trim())
                : resourceAccessDomain.trim();
        if ("local".equalsIgnoreCase(uploadMode)) {
            String normalizedLocalDomain =
                    commonDomain.isBlank() ? (Objects.isNull(localDomain) ? "" : localDomain.trim()) : commonDomain;
            while (normalizedLocalDomain.endsWith("/") && normalizedLocalDomain.length() > 1) {
                normalizedLocalDomain = normalizedLocalDomain.substring(0, normalizedLocalDomain.length() - 1);
            }
            if (normalizedLocalDomain.endsWith(LOCAL_PROFILE_PATH)) {
                return normalizedLocalDomain;
            }
            return normalizedLocalDomain + LOCAL_PROFILE_PATH;
        }
        return commonDomain;
    }

    public String getEffectiveResourceAccessDomain() {
        return getEffectiveCdnDomain();
    }

    public String getEffectivePrefix() {
        if ("cos".equalsIgnoreCase(uploadMode)) {
            return cosPrefix;
        }
        if ("qiniu".equalsIgnoreCase(uploadMode)) {
            return qiniuPrefix;
        }
        return prefix;
    }
}
