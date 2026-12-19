package cn.tolim.righthand.communal.oss.factory;

import cn.hutool.core.util.IdUtil;
import cn.tolim.righthand.communal.config.RightHandAppConfig;
import cn.tolim.righthand.communal.constant.Constants;
import cn.tolim.righthand.communal.integration.oss.core.OssTemplate;
import cn.tolim.righthand.communal.oss.entity.UploadResult;
import cn.tolim.righthand.communal.utils.StringUtils;
import cn.tolim.righthand.communal.utils.spring.SpringUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

public final class OssFactory {

    private static final MediaOssClient CLIENT = new MediaOssClient();

    private OssFactory() {}

    public static MediaOssClient instance() {
        return CLIENT;
    }

    public static final class MediaOssClient {

        public UploadResult uploadSuffix(byte[] bytes, String suffix, String contentType) throws IOException {
            if (bytes == null || bytes.length == 0) {
                throw new IOException("empty upload bytes");
            }
            String safeSuffix = StringUtils.isNotBlank(suffix) ? suffix : ".bin";
            if (!safeSuffix.startsWith(".")) {
                safeSuffix = "." + safeSuffix;
            }
            String fileName = IdUtil.fastSimpleUUID() + safeSuffix;

            try {
                OssTemplate ossTemplate = SpringUtils.getBean(OssTemplate.class);
                if (ossTemplate != null) {
                    String url = ossTemplate.uploadBytes(bytes, fileName, null);
                    return UploadResult.builder().url(url).filename(fileName).build();
                }
            } catch (Exception ignore) {
            }

            Path dir = Paths.get(RightHandAppConfig.getProfile(), "media");
            Files.createDirectories(dir);
            Path file = dir.resolve(fileName);
            Files.write(file, bytes);
            String url = Constants.RESOURCE_PREFIX + "/media/" + fileName;
            return UploadResult.builder().url(url).filename(fileName).build();
        }
    }
}
