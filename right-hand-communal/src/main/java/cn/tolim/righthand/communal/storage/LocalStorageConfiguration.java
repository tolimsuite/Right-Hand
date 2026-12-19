package cn.tolim.righthand.communal.storage;

import cn.tolim.righthand.communal.integration.core.service.ConfigService;
import java.util.*;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.*;
import org.springframework.core.env.ConfigurableEnvironment;

@Configuration(proxyBeanMethods = false)
public class LocalStorageConfiguration {
    @Bean(initMethod = "initialize")
    public LocalStorageBootstrap localStorageRootBootstrap(
            ConfigService configs, ConfigurableEnvironment environment, List<LocalStorageAreaProvider> providers) {
        return new LocalStorageBootstrap(configs, environment, providers);
    }

    @Bean
    public static BeanFactoryPostProcessor localStorageInitializationOrder() {
        return factory -> {
            Set<String> consumers = new LinkedHashSet<>();
            for (String provider : factory.getBeanNamesForType(LocalStorageAreaProvider.class, false, false)) {
                LocalStorageAreaProvider areas = factory.getBean(provider, LocalStorageAreaProvider.class);
                consumers.addAll(areas.dependentBeans());
            }
            for (Class<?> type : List.of(
                    org.springframework.boot.web.server.autoconfigure.ServerProperties.class,
                    org.springframework.boot.servlet.autoconfigure.MultipartProperties.class))
                consumers.addAll(Arrays.asList(factory.getBeanNamesForType(type, false, false)));
            for (String name : consumers)
                if (factory.containsBeanDefinition(name)) {
                    var definition = factory.getBeanDefinition(name);
                    Set<String> depends = new LinkedHashSet<>();
                    if (definition.getDependsOn() != null) depends.addAll(Arrays.asList(definition.getDependsOn()));
                    depends.add("localStorageRootBootstrap");
                    definition.setDependsOn(depends.toArray(String[]::new));
                }
        };
    }
}
