package cn.tolim.righthand.request.config;

import cn.tolim.righthand.plugin.protocol.PluginPackageStore;
import cn.tolim.righthand.plugin.protocol.ProtocolRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Path;
import java.time.Clock;

@Configuration(proxyBeanMethods = false)
public class ProtocolConfiguration {

    @Bean
    public ProtocolRegistry protocolRegistry() {
        return new ProtocolRegistry();
    }

    @Bean
    public PluginPackageStore pluginPackageStore(
            @Value("${right-hand.plugins.root:./data/plugins}") String root) {
        return new PluginPackageStore(Path.of(root), Clock.systemUTC());
    }
}
