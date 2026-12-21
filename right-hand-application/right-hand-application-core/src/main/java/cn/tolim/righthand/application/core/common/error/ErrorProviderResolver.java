package cn.tolim.righthand.application.core.common.error;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ErrorProviderResolver {
    private static final long CACHE_TTL_MILLIS = 5L * 60L * 1000L;
    private static final int CACHE_MAX_SIZE = 1024;
    private static final String EMPTY_PROVIDER_CODE = "";

    private final IRightHandAiModelService aiModelService;
    private final IRightHandAiProviderService aiProviderService;
    private final ConcurrentMap<String, CacheEntry> cache = new ConcurrentHashMap<>();

    public String resolve(String modelCode) {
        if (StrUtil.isBlank(modelCode)) {
            return null;
        }
        long now = System.currentTimeMillis();
        CacheEntry cached = cache.get(modelCode);
        if (Objects.nonNull(cached) && cached.expiresAt() > now) {
            return StrUtil.blankToDefault(cached.providerCode(), null);
        }

        synchronized (cache) {
            now = System.currentTimeMillis();
            cached = cache.get(modelCode);
            if (Objects.nonNull(cached) && cached.expiresAt() > now) {
                return StrUtil.blankToDefault(cached.providerCode(), null);
            }

            try {
                String providerCode = loadProviderCode(modelCode);
                removeExpiredEntries(now);
                if (cache.size() >= CACHE_MAX_SIZE) {
                    cache.remove(cache.keySet().iterator().next());
                }
                cache.put(
                        modelCode,
                        new CacheEntry(
                                StrUtil.blankToDefault(providerCode, EMPTY_PROVIDER_CODE),
                                System.currentTimeMillis() + CACHE_TTL_MILLIS));
                return providerCode;
            } catch (Exception e) {
                log.error(Messages.get("log.application_core.common.error.error_provider_resolver.1", modelCode), e);
                return null;
            }
        }
    }

    private void removeExpiredEntries(long now) {
        cache.entrySet().removeIf(entry -> entry.getValue().expiresAt() <= now);
    }

    private String loadProviderCode(String modelCode) {
        RightHandAiModel model = aiModelService
                .list(Wrappers.<RightHandAiModel>lambdaQuery()
                        .select(RightHandAiModel::getProviderId)
                        .eq(RightHandAiModel::getModelCode, modelCode)
                        .eq(RightHandAiModel::getDelFlag, "0")
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(model) || Objects.isNull(model.getProviderId())) {
            return null;
        }
        RightHandAiProvider provider = aiProviderService
                .list(Wrappers.<RightHandAiProvider>lambdaQuery()
                        .select(RightHandAiProvider::getProviderCode)
                        .eq(RightHandAiProvider::getId, model.getProviderId())
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        return Objects.isNull(provider) ? null : provider.getProviderCode();
    }

    private record CacheEntry(String providerCode, long expiresAt) {}
}
