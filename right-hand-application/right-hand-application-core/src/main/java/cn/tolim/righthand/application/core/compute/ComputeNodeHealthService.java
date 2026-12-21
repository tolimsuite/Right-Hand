package cn.tolim.righthand.application.core.compute;

import cn.tolim.righthand.application.core.compute.mapper.RightHandComputeNodeMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class ComputeNodeHealthService {
    private final RightHandComputeNodeMapper nodes;
    private final ComputeNodeProbeService probes;
    private final ComputeWorkerClient worker;
    private final ComputeCredentialCodec credentials;
    private final TransactionTemplate transactions;

    public ComputeNodeHealthService(
            RightHandComputeNodeMapper nodes,
            ComputeNodeProbeService probes,
            ComputeWorkerClient worker,
            ComputeCredentialCodec credentials,
            PlatformTransactionManager tm) {
        this.nodes = nodes;
        this.probes = probes;
        this.worker = worker;
        this.credentials = credentials;
        this.transactions = new TransactionTemplate(tm);
    }

    public ComputeNodeProbeService.Result refresh(String key, Long actor) {
        ComputeResourcePolicy.key(key);
        var node = nodes.selectById(key);
        if (node == null)
            throw new ServiceException(
                    Messages.get("error.application_core.compute.compute_node_activation_service.1"), 404);
        if (node.getActiveRevision() == null)
            throw new ServiceException(
                    Messages.get("error.application_core.compute.compute_node_health_service.1"), 409);
        var version = nodes.readRevision(key, node.getActiveRevision());
        if (version == null || version.getDraftCredentialCiphertext() == null)
            throw new ServiceException(
                    Messages.get("error.application_core.compute.compute_node_health_service.2"), 409);
        var config = JSON.parseObject(version.getDraftConfigJson(), ComputeNodeConfiguration.class);
        ComputeNodeProbeService.Result observation = null;
        RuntimeException failure = null;
        try {
            String secret = credentials.decrypt(version.getDraftWorkerId(), version.getDraftCredentialCiphertext());
            var result = probes.inspect(new ComputeNodeProbeService.Connection(
                    config.endpoint(),
                    version.getDraftWorkerId(),
                    secret,
                    key,
                    Objects.requireNonNullElse(config.tlsCaPem(), "")));
            var status = worker.call(
                    config.endpoint(),
                    version.getDraftWorkerId(),
                    secret,
                    "/v1/configuration/status",
                    Map.of(),
                    config.tlsCaPem());
            if (!key.equals(status.getString("nodeKey"))
                    || status.getLongValue("configVersion") != node.getActiveRevision()
                    || !ComputeWorkerClient.digest(config).equals(status.getString("configurationDigest")))
                throw new ServiceException(
                        Messages.get("error.application_core.compute.compute_node_health_service.3"), 409);
            observation = result;
        } catch (RuntimeException unavailable) {
            failure = unavailable;
        }
        var observed = observation;
        transactions.executeWithoutResult(status -> {
            var current = nodes.lock(key);
            if (current == null
                    || !Objects.equals(node.getActiveRevision(), current.getActiveRevision())
                    || !Objects.equals(node.getState(), current.getState())
                    || !Objects.equals(node.getHealthGeneration(), current.getHealthGeneration()))
                throw new ServiceException(
                        Messages.get("error.application_core.compute.compute_node_health_service.4"), 409);
            current.setHealthJson(observed == null ? null : JSON.toJSONString(observed));
            current.setHealthCheckedAt(new Date());
            current.setHealthStatus(observed == null ? "UNAVAILABLE" : "ONLINE");
            current.setHealthGeneration(Objects.requireNonNullElse(current.getHealthGeneration(), 0L) + 1);
            nodes.updateById(current);
        });
        if (failure != null) {
            if (failure instanceof ServiceException expected) throw expected;
            throw new ServiceException(
                    Messages.get("error.application_core.compute.compute_node_health_service.5"), 503);
        }
        return observation;
    }

    @Transactional(rollbackFor = Exception.class)
    public void maintenance(String key, boolean enabled) {
        ComputeResourcePolicy.key(key);
        var node = nodes.lock(key);
        if (node == null)
            throw new ServiceException(
                    Messages.get("error.application_core.compute.compute_node_activation_service.1"), 404);
        if (node.getActiveRevision() == null)
            throw new ServiceException(
                    Messages.get("error.application_core.compute.compute_node_health_service.6"), 409);
        node.setState(enabled ? "MAINTENANCE" : "ACTIVE");
        node.setHealthGeneration(Objects.requireNonNullElse(node.getHealthGeneration(), 0L) + 1);
        node.setHealthCheckedAt(null);
        node.setHealthJson(null);
        node.setHealthStatus("UNCHECKED");
        nodes.updateById(node);
    }
}
