package cn.tolim.righthand.application.core.upgrade.service;

import cn.tolim.righthand.application.core.upgrade.client.UpdaterClient;
import cn.tolim.righthand.application.core.upgrade.dto.DeploymentConfigVo;
import cn.tolim.righthand.application.core.upgrade.dto.NginxConfigRequest;
import cn.tolim.righthand.application.core.upgrade.dto.UpdaterStatusVo;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSONObject;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class NginxManagementService {
    private final UpdaterClient updaterClient;

    public DeploymentConfigVo configuration() {
        UpdaterStatusVo status = updaterClient.detect();
        if (Objects.isNull(status.getDeploymentConfig())) {
            throw failure(Messages.get("error.application_core.upgrade.service.nginx_management_service.1"));
        }
        return status.getDeploymentConfig();
    }

    public String submit(String action, NginxConfigRequest request) {
        if (!Objects.equals(action, "NGINX_VALIDATE")
                && !Objects.equals(action, "NGINX_APPLY")
                && !Objects.equals(action, "NGINX_ROLLBACK")) {
            throw failure(Messages.get("error.application_core.upgrade.service.nginx_management_service.2"));
        }
        UpdaterStatusVo status = updaterClient.detect();
        DeploymentConfigVo config = status.getDeploymentConfig();
        if (!status.isReady()
                || Objects.isNull(config)
                || Objects.isNull(config.getValues())
                || !Objects.equals("true", config.getValues().get("NGINX_MANAGEMENT_AVAILABLE"))) {
            throw failure(Messages.get("error.application_core.upgrade.service.nginx_management_service.3"));
        }
        if (!Objects.equals(request.getExpectedRevision(), config.getValues().get("NGINX_REVISION"))) {
            throw failure(Messages.get("error.application_core.upgrade.service.nginx_management_service.4"));
        }
        JSONObject values = new JSONObject();
        if (!Objects.equals(action, "NGINX_ROLLBACK")) {
            requireValue(values, "NGINX_BACKEND_ORIGIN", request.getBackendOrigin());
            requireValue(values, "NGINX_MAX_BODY_MB", request.getMaxBodyMb());
            requireValue(values, "NGINX_READ_TIMEOUT_SECONDS", request.getReadTimeoutSeconds());
            requireValue(values, "NGINX_CONNECT_TIMEOUT_SECONDS", request.getConnectTimeoutSeconds());
            String extra = Objects.toString(request.getExtraDirectives(), "").trim();
            if (extra.contains("\n") || extra.contains("\r") || extra.contains("\0")) {
                throw failure(Messages.get("error.application_core.upgrade.service.nginx_management_service.5"));
            }
            values.put("NGINX_EXTRA_DIRECTIVES", extra);
        }
        JSONObject task = new JSONObject();
        task.put("schemaVersion", 1);
        task.put("taskId", UUID.randomUUID().toString());
        task.put("action", action);
        task.put("requestedAt", Instant.now().toString());
        task.put("nginxRevision", request.getExpectedRevision());
        task.put("configValues", values);
        updaterClient.submitTask(task);
        log.info(Messages.get(
                "log.application_core.upgrade.service.nginx_management_service.1", action, task.getString("taskId")));
        return task.getString("taskId");
    }

    private void requireValue(Map<String, Object> values, String key, String value) {
        if (Objects.isNull(value)
                || value.isBlank()
                || value.contains("\n")
                || value.contains("\r")
                || value.contains("\0")) {
            throw failure(Messages.get("error.application_core.upgrade.service.nginx_management_service.6"));
        }
        values.put(key, value.trim());
    }

    private ServiceException failure(String message) {
        log.info(Messages.get("log.application_core.upgrade.service.nginx_management_service.2", message));
        return new ServiceException(message);
    }
}
