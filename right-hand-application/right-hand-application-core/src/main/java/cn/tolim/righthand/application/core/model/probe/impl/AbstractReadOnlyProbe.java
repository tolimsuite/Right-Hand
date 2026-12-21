package cn.tolim.righthand.application.core.model.probe.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.tolim.righthand.application.core.model.probe.ProbeResult;
import cn.tolim.righthand.application.core.model.probe.ProviderProbe;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.communal.constant.HttpConstants;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public abstract class AbstractReadOnlyProbe implements ProviderProbe {

    protected abstract String resolvePath(RightHandAiModel model, RightHandAiProvider provider);

    protected List<String> resolvePaths(RightHandAiModel model, RightHandAiProvider provider) {
        return Collections.singletonList(resolvePath(model, provider));
    }

    protected HttpRequest buildRequest(String url, RightHandAiModel model, RightHandAiProvider provider) {
        return HttpRequest.get(url);
    }

    protected void applyAuth(HttpRequest request, RightHandAiProvider provider) {
        ProbeHttpSupport.applyBearerAuth(request, provider);
    }

    protected abstract ProbeResult interpret(
            RightHandAiModel model, RightHandAiProvider provider, ProbeHttpResponse response);

    protected ProbeResult interpretPath(
            RightHandAiModel model, RightHandAiProvider provider, String path, ProbeHttpResponse response) {
        return interpret(model, provider, response);
    }

    @Override
    public ProbeResult probe(RightHandAiModel model, RightHandAiProvider provider) {
        ProbeResult invalid = ProbeHttpSupport.validateProvider(provider);
        if (Objects.nonNull(invalid)) {
            return invalid;
        }
        final List<String> paths;
        try {
            paths = resolvePaths(model, provider);
        } catch (IllegalArgumentException ex) {
            log.error(Messages.get(
                    "log.application_core.model.probe.impl.abstract_read_only_probe.1",
                    provider.getProviderCode(),
                    protocol(),
                    ex.getMessage()));
            return ProbeResult.fail(
                    Messages.get("error.application_core.model.probe.impl.abstract_read_only_probe.1"),
                    ex.getMessage());
        }
        if (paths == null || paths.isEmpty()) {
            return ProbeResult.fail(
                    Messages.get("error.application_core.model.probe.impl.abstract_read_only_probe.2"),
                    Messages.get("error.application_core.model.probe.impl.abstract_read_only_probe.3"));
        }
        for (String path : paths) {
            if (StrUtil.isBlank(path)) {
                return ProbeResult.fail(
                        Messages.get("error.application_core.model.probe.impl.abstract_read_only_probe.2"),
                        Messages.get("error.application_core.model.probe.impl.abstract_read_only_probe.3"));
            }
            String url = ProbeHttpSupport.buildUrl(provider.getBaseUrl(), path);
            try {
                HttpRequest request = buildRequest(url, model, provider)
                        .header(HttpConstants.HEADER_CONTENT_TYPE, HttpConstants.CONTENT_TYPE_JSON, true);
                applyAuth(request, provider);
                ProbeHttpResponse response = ProbeHttpSupport.execute(request);
                ProbeResult commonFailure = ProbeHttpSupport.classifyCommonFailure(response);
                if (Objects.nonNull(commonFailure)) {
                    log.error(Messages.get(
                            "log.application_core.model.probe.impl.abstract_read_only_probe.2",
                            provider.getProviderCode(),
                            protocol(),
                            response.status()));
                    return commonFailure;
                }
                ProbeResult interpreted = interpretPath(model, provider, path, response);
                if (Objects.nonNull(interpreted) && interpreted.isOk()) {
                    return interpreted;
                }
                if (!ProbeHttpSupport.isReadOnlyRouteUnavailable(response)) {
                    return interpreted;
                }
                log.info(Messages.get(
                        "log.application_core.model.probe.impl.abstract_read_only_probe.3",
                        provider.getProviderCode(),
                        protocol(),
                        response.status()));
            } catch (Exception e) {
                log.error(Messages.get(
                        "log.application_core.model.probe.impl.abstract_read_only_probe.4",
                        provider.getProviderCode(),
                        protocol(),
                        e.getMessage()));
                return ProbeResult.fail(
                        Messages.get("error.application_core.model.probe.impl.abstract_read_only_probe.4"),
                        e.getClass().getSimpleName() + ": " + e.getMessage());
            }
        }
        return ProbeHttpSupport.gatewayOnlyForUnavailableReadOnlyRoute();
    }
}
