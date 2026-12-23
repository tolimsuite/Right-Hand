package cn.tolim.righthand.application.core.platform.service;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.heart.HeartModelRouteService;
import cn.tolim.righthand.application.core.heart.HeartRouteView;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.vo.ProviderUpstreamModelListVO;
import cn.tolim.righthand.application.core.platform.vo.ProviderUpstreamModelVO;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Reads an OpenAI-compatible upstream model list with the credentials already saved on a provider.
 * This is a read-only discovery call: it never creates models, generates content or charges credits.
 */
@Service
@RequiredArgsConstructor
public class ProviderUpstreamDiscoveryService {
    private static final String KEY_PREFIX = "application_core.platform.service.provider_upstream_discovery_service.";
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(20);
    private static final String DEFAULT_AUTH_HEADER = "Authorization";
    private static final String DEFAULT_AUTH_PREFIX = "Bearer ";

    private final IRightHandAiProviderService providerService;
    private final HeartModelRouteService heartModelRouteService;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public ProviderUpstreamModelListVO discover(Long providerId) {
        RightHandAiProvider provider =
                providerId == null ? null : providerService.selectRightHandAiProviderById(providerId);
        if (provider == null) {
            throw new ServiceException(Messages.get("error." + KEY_PREFIX + "1"));
        }
        if (!"0".equals(provider.getStatus())) {
            throw new ServiceException(Messages.get("error." + KEY_PREFIX + "2"));
        }
        if ("OFFICIAL".equalsIgnoreCase(provider.getProviderCategory())) {
            return discoverOfficial(provider);
        }
        String baseUrl = normalizeBaseUrl(provider.getBaseUrl());
        String apiKey = StrUtil.trim(provider.getApiKey());
        if (StrUtil.isBlank(apiKey)) {
            throw new ServiceException(Messages.get("error." + KEY_PREFIX + "4"));
        }
        String authHeader = StrUtil.isBlank(provider.getAuthHeader())
                ? DEFAULT_AUTH_HEADER
                : provider.getAuthHeader().trim();
        String authValue = buildAuthValue(provider.getAuthPrefix(), apiKey);
        List<String> candidates = candidateUrls(baseUrl);
        int lastStatus = -1;
        String lastFailure = null;
        for (String endpoint : candidates) {
            HttpRequest request;
            try {
                request = HttpRequest.newBuilder(URI.create(endpoint))
                        .timeout(REQUEST_TIMEOUT)
                        .header("Accept", "application/json")
                        .header(authHeader, authValue)
                        .GET()
                        .build();
            } catch (IllegalArgumentException invalid) {
                throw new ServiceException(Messages.get("error." + KEY_PREFIX + "3"));
            }
            HttpResponse<String> response;
            try {
                response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new ServiceException(Messages.get("error." + KEY_PREFIX + "7", "interrupted"));
            } catch (IOException failure) {
                lastFailure = failure.getClass().getSimpleName();
                continue;
            }
            int status = response.statusCode();
            if (status == 401 || status == 403) {
                throw new ServiceException(Messages.get("error." + KEY_PREFIX + "5", status));
            }
            if (status == 404 || status == 405) {
                lastStatus = status;
                continue;
            }
            if (status < 200 || status >= 300) {
                throw new ServiceException(Messages.get("error." + KEY_PREFIX + "6", status));
            }
            List<ProviderUpstreamModelVO> models = parseModels(response.body());
            if (models == null) {
                lastStatus = status;
                continue;
            }
            return toResult(provider, endpoint, models);
        }
        if (lastStatus == 200) {
            throw new ServiceException(Messages.get("error." + KEY_PREFIX + "8"));
        }
        if (lastStatus > 0) {
            throw new ServiceException(Messages.get("error." + KEY_PREFIX + "6", lastStatus));
        }
        throw new ServiceException(
                Messages.get("error." + KEY_PREFIX + "7", StrUtil.blankToDefault(lastFailure, "unknown")));
    }

    /**
     * Official TokenHub providers are backed by the Heart registry rather than an
     * OpenAI-compatible /models endpoint. Reading the local registry keeps this operation
     * read-only and never calls a paid upstream just to list model identifiers.
     */
    private ProviderUpstreamModelListVO discoverOfficial(RightHandAiProvider provider) {
        List<HeartRouteView> routes =
                heartModelRouteService == null ? List.of() : heartModelRouteService.catalogRoutes();
        Map<String, ProviderUpstreamModelVO> models = new LinkedHashMap<>();
        for (HeartRouteView route : routes == null ? List.<HeartRouteView>of() : routes) {
            if (route == null || !"active".equalsIgnoreCase(route.getStatus())) continue;
            if (StrUtil.isNotBlank(route.getProvider())
                    && StrUtil.isNotBlank(provider.getProviderCode())
                    && !route.getProvider().equalsIgnoreCase(provider.getProviderCode())) continue;
            String id = StrUtil.blankToDefault(route.getModelName(), route.getRouteKey());
            if (StrUtil.isBlank(id)) continue;
            models.putIfAbsent(id.trim(), new ProviderUpstreamModelVO(id.trim(), route.getVendor()));
        }
        if (models.isEmpty()) {
            throw new ServiceException(Messages.get("error." + KEY_PREFIX + "9"));
        }
        ProviderUpstreamModelListVO result = new ProviderUpstreamModelListVO();
        result.setProviderId(provider.getId());
        result.setProviderName(provider.getProviderName());
        result.setProviderCode(provider.getProviderCode());
        result.setEndpoint("heart:registry");
        result.setModels(new ArrayList<>(models.values()));
        return result;
    }

    private static ProviderUpstreamModelListVO toResult(
            RightHandAiProvider provider, String endpoint, List<ProviderUpstreamModelVO> models) {
        ProviderUpstreamModelListVO result = new ProviderUpstreamModelListVO();
        result.setProviderId(provider.getId());
        result.setProviderName(provider.getProviderName());
        result.setProviderCode(provider.getProviderCode());
        result.setEndpoint(endpoint);
        result.setModels(models);
        return result;
    }

    private static String normalizeBaseUrl(String raw) {
        if (StrUtil.isBlank(raw)) {
            throw new ServiceException(Messages.get("error." + KEY_PREFIX + "3"));
        }
        String base = raw.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        try {
            URI uri = URI.create(base);
            String scheme = uri.getScheme();
            if (scheme == null
                    || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))
                    || StrUtil.isBlank(uri.getHost())
                    || uri.getUserInfo() != null
                    || uri.getQuery() != null
                    || uri.getFragment() != null) {
                throw new IllegalArgumentException("unsupported base URL");
            }
        } catch (IllegalArgumentException invalid) {
            throw new ServiceException(Messages.get("error." + KEY_PREFIX + "3"));
        }
        return base;
    }

    private static List<String> candidateUrls(String baseUrl) {
        List<String> urls = new ArrayList<>();
        if (baseUrl.toLowerCase(Locale.ROOT).endsWith("/v1")) {
            urls.add(baseUrl + "/models");
        } else {
            urls.add(baseUrl + "/v1/models");
            urls.add(baseUrl + "/models");
        }
        return urls;
    }

    private static String buildAuthValue(String configuredPrefix, String apiKey) {
        String prefix = configuredPrefix == null ? DEFAULT_AUTH_PREFIX : configuredPrefix.trim();
        if (prefix.isEmpty()) {
            return apiKey;
        }
        return prefix + (prefix.endsWith(" ") ? "" : " ") + apiKey;
    }

    private static List<ProviderUpstreamModelVO> parseModels(String body) {
        if (StrUtil.isBlank(body)) {
            return null;
        }
        Object parsed;
        try {
            parsed = JSON.parse(body);
        } catch (RuntimeException invalidJson) {
            return null;
        }
        JSONArray array = null;
        if (parsed instanceof JSONArray direct) {
            array = direct;
        } else if (parsed instanceof JSONObject root) {
            Object data = root.get("data");
            if (data instanceof JSONArray dataArray) {
                array = dataArray;
            } else if (root.get("models") instanceof JSONArray modelsArray) {
                array = modelsArray;
            }
        }
        if (array == null) {
            return null;
        }
        Map<String, ProviderUpstreamModelVO> models = new LinkedHashMap<>();
        for (Object item : array) {
            String id = null;
            String ownedBy = null;
            if (item instanceof String text) {
                id = text;
            } else if (item instanceof JSONObject object) {
                id = firstNonBlank(object.getString("id"), object.getString("name"), object.getString("model"));
                ownedBy = firstNonBlank(object.getString("owned_by"), object.getString("ownedBy"));
            }
            if (StrUtil.isBlank(id)) {
                continue;
            }
            String normalized = id.trim();
            models.putIfAbsent(normalized, new ProviderUpstreamModelVO(normalized, ownedBy));
        }
        return new ArrayList<>(models.values());
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (StrUtil.isNotBlank(value)) {
                return value;
            }
        }
        return null;
    }
}
