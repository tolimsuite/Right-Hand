package cn.tolim.righthand.mgt.config.test;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.tolim.righthand.application.core.model.probe.ProbeResult;
import cn.tolim.righthand.application.core.model.probe.impl.ProbeHttpResponse;
import cn.tolim.righthand.application.core.model.probe.impl.ProbeHttpSupport;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;

@Slf4j
final class ProviderConnectivitySupport {

    private ProviderConnectivitySupport() {}

    static ProbeResult checkBaseUrl(String baseUrl, String providerTag) {
        if (StrUtil.isBlank(baseUrl)) {
            log.error(Messages.get("log.mgt.config.test.provider_connectivity_support.1", providerTag));
            return ProbeResult.fail(
                    Messages.get("error.application_core.model.probe.impl.probe_http_support.1"),
                    Messages.get("error.application_core.model.probe.impl.probe_http_support.2"));
        }
        try (HttpResponse response = HttpRequest.get(baseUrl.trim())
                .setConnectionTimeout(ProbeHttpSupport.CONNECT_TIMEOUT_MS)
                .setReadTimeout(ProbeHttpSupport.READ_TIMEOUT_MS)
                .execute()) {
            ProbeHttpResponse snapshot =
                    new ProbeHttpResponse(response.getStatus(), response.body(), response.header("Content-Type"));
            if (ProbeHttpSupport.isHttpSuccess(snapshot)) {
                ProbeResult result = ProbeResult.ok(Messages.get(
                        "message.application_core.model.probe.impl.abstract_gateway_reachability_probe.1"));
                result.setDetail(
                        Messages.get("error.application_core.model.probe.impl.abstract_gateway_reachability_probe.1"));
                return result;
            }
            if (ProbeHttpSupport.isHttpRedirect(snapshot)) {
                return ProbeHttpSupport.gatewayOnlyForRedirect(snapshot);
            }
            ProbeResult commonFailure = ProbeHttpSupport.classifyCommonFailure(snapshot);
            if (Objects.nonNull(commonFailure)) {
                log.error(Messages.get(
                        "log.mgt.config.test.provider_connectivity_support.2", providerTag, response.getStatus()));
                return commonFailure;
            }
            if (ProbeHttpSupport.isReadOnlyRouteUnavailable(snapshot)) {
                log.info(Messages.get(
                        "log.mgt.config.test.provider_connectivity_support.3", providerTag, response.getStatus()));
                return ProbeHttpSupport.gatewayOnlyForUnavailableReadOnlyRoute();
            }
            log.error(Messages.get(
                    "log.mgt.config.test.provider_connectivity_support.2", providerTag, response.getStatus()));
            return ProbeHttpSupport.unexpected(snapshot);
        } catch (Exception e) {
            log.error(Messages.get("log.mgt.config.test.provider_connectivity_support.4", providerTag, e.getMessage()));
            return ProbeResult.fail(
                    Messages.get("error.application_core.model.probe.impl.abstract_read_only_probe.4"),
                    e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }
}
