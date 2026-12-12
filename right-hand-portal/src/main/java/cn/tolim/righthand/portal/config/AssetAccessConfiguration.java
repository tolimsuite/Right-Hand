package cn.tolim.righthand.portal.config;

import cn.tolim.righthand.canvas.transfer.AssetContentAccessService;
import cn.tolim.righthand.domain.canvas.ShareRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
public class AssetAccessConfiguration {

    @Bean
    public AssetContentAccessService assetContentAccessService(ShareRepository shareRepository) {
        return new AssetContentAccessService(shareRepository, Clock.systemUTC());
    }
}
