package cn.tolim.righthand.mgt.config.test;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.heart.HeartGatewayProperties;
import cn.tolim.righthand.application.core.heart.HeartModelRouteService;
import cn.tolim.righthand.application.core.heart.HeartRouteCatalog;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.communal.config.test.ConfigTestResult;
import cn.tolim.righthand.support.i18n.Messages;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ProviderConnectivityAdminService {
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);
    private static final String KEY_PREFIX = "mgt.config.test.provider_connectivity_admin_service.";

    private final IRightHandAiProviderService providerService;
    private final HeartGatewayProperties heartGatewayProperties;
    private final HeartModelRouteService heartModelRoutes;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public ConfigTestResult test(Long providerId) {
        long started = System.nanoTime();
        ConfigTestResult result;
        try {
            RightHandAiProvider provider =
                    providerId == null ? null : providerService.selectRightHandAiProviderById(providerId);
            if (provider == null) {
                result = ConfigTestResult.fail(Messages.get("error." + KEY_PREFIX + "1"));
            } else if (!"0".equals(provider.getStatus())) {
                result = ConfigTestResult.fail(Messages.get("error." + KEY_PREFIX + "2"));
            } else if (provider.getBaseUrl() == null || provider.getBaseUrl().isBlank()) {
                result = ConfigTestResult.fail(Messages.get("error." + KEY_PREFIX + "3"));
            } else if (isHeartGateway(provider)) {
                result = probeHeartGateway(provider);
            } else {
                result = probeGateway(provider);
            }
        } catch (RuntimeException error) {
            result = ConfigTestResult.fail(Messages.get("error." + KEY_PREFIX + "4"));
            result.setDetails(
                    Messages.get("error." + KEY_PREFIX + "9", error.getClass().getSimpleName(), error.getMessage()));
        }
        result.setElapsedMs((System.nanoTime() - started) / 1_000_000L);
        return result;
    }

    private boolean isHeartGateway(RightHandAiProvider provider) {
        if (heartGatewayProperties == null || !heartGatewayProperties.isEnabled()) return false;
        String configured = trimTrailingSlash(heartGatewayProperties.getBaseUrl());
        return !configured.isBlank() && configured.equalsIgnoreCase(trimTrailingSlash(provider.getBaseUrl()));
    }

    private static String trimTrailingSlash(String value) {
        String result = value == null ? "" : value.trim();
        while (result.endsWith("/")) result = result.substring(0, result.length() - 1);
        return result;
    }

    private ConfigTestResult probeHeartGateway(RightHandAiProvider provider) {
        ConfigTestResult result;
        try {
            HeartRouteCatalog catalog = heartModelRoutes.listRoutes(null, null);
            long active = catalog.getModels().stream()
                    .filter(route -> route != null && "active".equalsIgnoreCase(StrUtil.trim(route.getStatus())))
                    .count();
            if (catalog.isDegraded()) {
                result = ConfigTestResult.fail(Messages.get(
                        "error." + KEY_PREFIX + "12", StrUtil.blankToDefault(catalog.getDegradationReason(), "-")));
            } else if (!catalog.isRoutingEnabled()) {
                result = ConfigTestResult.fail(Messages.get("error." + KEY_PREFIX + "10"));
            } else if (catalog.getModels().isEmpty()) {
                result = ConfigTestResult.fail(Messages.get("error." + KEY_PREFIX + "11"));
            } else {
                result = ConfigTestResult.ok(Messages.get(
                        "message." + KEY_PREFIX + "7", catalog.getModels().size()));
                result.setDetails(Messages.get("message." + KEY_PREFIX + "8", active));
            }
        } catch (RuntimeException error) {
            result = ConfigTestResult.fail(Messages.get("error." + KEY_PREFIX + "4"));
            result.setDetails(
                    Messages.get("error." + KEY_PREFIX + "9", error.getClass().getSimpleName(), error.getMessage()));
        }
        result.setProvider(provider.getProviderCode());
        return result;
    }

    private ConfigTestResult probeGateway(RightHandAiProvider provider) {
        URI uri;
        try {
            uri = URI.create(provider.getBaseUrl().trim());
            String scheme = uri.getScheme();
            if (scheme == null
                    || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))
                    || uri.getHost() == null) {
                return ConfigTestResult.fail(Messages.get("error." + KEY_PREFIX + "5"));
            }
        } catch (IllegalArgumentException invalid) {
            return ConfigTestResult.fail(Messages.get("error." + KEY_PREFIX + "5"));
        }
        try {
            HttpRequest request =
                    HttpRequest.newBuilder(uri).timeout(REQUEST_TIMEOUT).GET().build();
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            int status = response.statusCode();
            ConfigTestResult result;
            if (status >= 200 && status < 300) {
                result = ConfigTestResult.ok(Messages.get("message." + KEY_PREFIX + "1", status));
            } else if (status >= 300 && status < 400) {
                result = ConfigTestResult.ok(Messages.get("message." + KEY_PREFIX + "2", status));
            } else if (status == 401 || status == 403) {
                result = ConfigTestResult.ok(Messages.get("message." + KEY_PREFIX + "3"));
            } else if (status >= 400 && status < 500) {
                result = ConfigTestResult.ok(Messages.get("message." + KEY_PREFIX + "4", status));
            } else {
                result = ConfigTestResult.fail(Messages.get("error." + KEY_PREFIX + "6", status));
            }
            result.setDetails(Messages.get("message." + KEY_PREFIX + "5", uri.toString(), status));
            result.setProvider(provider.getProviderCode());
            return result;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return ConfigTestResult.fail(Messages.get("error." + KEY_PREFIX + "7"));
        } catch (Exception error) {
            ConfigTestResult result = ConfigTestResult.fail(Messages.get("error." + KEY_PREFIX + "8"));
            result.setProvider(provider.getProviderCode());
            result.setDetails(Messages.get(
                    "message." + KEY_PREFIX + "6",
                    uri.toString(),
                    error.getClass().getSimpleName() + ": " + error.getMessage()));
            return result;
        }
    }
}
