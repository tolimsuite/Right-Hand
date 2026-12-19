package cn.tolim.righthand.communal.integration.oss.config;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.integration.oss.properties.OssProperties;
import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import com.qcloud.cos.COSClient;
import com.qcloud.cos.ClientConfig;
import com.qcloud.cos.auth.BasicCOSCredentials;
import com.qcloud.cos.auth.COSCredentials;
import com.qcloud.cos.http.HttpProtocol;
import com.qcloud.cos.region.Region;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

@Configuration
@ComponentScan(basePackages = "cn.tolim.righthand.communal.integration.oss")
public class OssSpringConfig {
    @Bean(destroyMethod = "shutdown")
    public OSS ossClient(OssConfigManager configManager) {
        OssProperties properties = configManager.getOssProperties();

        if (StrUtil.isNotBlank(properties.getEndpoint())
                && StrUtil.isNotBlank(properties.getAccessKeyId())
                && StrUtil.isNotBlank(properties.getAccessKeySecret())) {
            return new OSSClientBuilder()
                    .build(properties.getEndpoint(), properties.getAccessKeyId(), properties.getAccessKeySecret());
        }

        return null;
    }

    @Bean(destroyMethod = "shutdown")
    public COSClient cosClient(OssConfigManager configManager) {
        OssProperties properties = configManager.getOssProperties();

        if (StrUtil.isNotBlank(properties.getCosRegion())
                && StrUtil.isNotBlank(properties.getCosSecretId())
                && StrUtil.isNotBlank(properties.getCosSecretKey())) {
            COSCredentials cred = new BasicCOSCredentials(properties.getCosSecretId(), properties.getCosSecretKey());
            ClientConfig clientConfig = new ClientConfig(new Region(properties.getCosRegion()));
            clientConfig.setHttpProtocol(HttpProtocol.https);
            return new COSClient(cred, clientConfig);
        }

        return null;
    }
}
