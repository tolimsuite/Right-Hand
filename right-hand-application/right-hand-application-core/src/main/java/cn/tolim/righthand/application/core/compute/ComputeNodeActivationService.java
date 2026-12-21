package cn.tolim.righthand.application.core.compute;

import cn.tolim.righthand.application.core.compute.mapper.RightHandComputeNodeMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class ComputeNodeActivationService {
    private final RightHandComputeNodeMapper nodes;
    private final ComputeCredentialCodec credentials;
    private final ComputeWorkerClient worker;
    private final ComputeNodeConfigurationService configurations;
    private final TransactionTemplate transactions;

    public ComputeNodeActivationService(
            RightHandComputeNodeMapper nodes,
            ComputeCredentialCodec credentials,
            ComputeWorkerClient worker,
            ComputeNodeConfigurationService configurations,
            PlatformTransactionManager tm) {
        this.nodes = nodes;
        this.credentials = credentials;
        this.worker = worker;
        this.configurations = configurations;
        this.transactions = new TransactionTemplate(tm);
    }

    public record Activate(String nodeKey, String expectedRevision) {}

    public ComputeNodeConfigurationService.View activate(Activate input, String actor) {
        ComputeResourcePolicy.key(input.nodeKey());
        var row = nodes.selectById(input.nodeKey());
        if (row == null)
            throw new ServiceException(
                    Messages.get("error.application_core.compute.compute_node_activation_service.1"), 404);
        if (!Objects.equals(input.expectedRevision(), String.valueOf(row.getRevision())))
            throw new ServiceException(
                    Messages.get("error.application_core.compute.compute_node_activation_service.2"), 409);
        if (row.getDraftWorkerId() == null
                || row.getDraftCredentialCiphertext() == null
                || row.getVerificationJson() == null)
            throw new ServiceException(
                    Messages.get("error.application_core.compute.compute_node_activation_service.3"), 409);
        if (row.getActiveRevision() != null) {
            var active = nodes.readRevision(row.getNodeKey(), row.getActiveRevision());
            if (active == null || !Objects.equals(active.getDraftWorkerId(), row.getDraftWorkerId()))
                throw new ServiceException(
                        Messages.get("error.application_core.compute.compute_node_activation_service.4"), 409);
        }
        var config = JSON.parseObject(row.getDraftConfigJson(), ComputeNodeConfiguration.class);
        if (config.slots().isEmpty())
            throw new ServiceException(
                    Messages.get("error.application_core.compute.compute_node_activation_service.5"), 400);
        String secret = credentials.decrypt(row.getDraftWorkerId(), row.getDraftCredentialCiphertext());
        var current = worker.call(
                config.endpoint(),
                row.getDraftWorkerId(),
                secret,
                "/v1/configuration/status",
                Map.of(),
                config.tlsCaPem());
        long version = current.getLongValue("configVersion");
        if (version < 0 || version > row.getRevision())
            throw new ServiceException(
                    Messages.get("error.application_core.compute.compute_node_activation_service.6"), 409);
        if (row.getActiveRevision() != null && version < row.getActiveRevision())
            throw new ServiceException(
                    Messages.get("error.application_core.compute.compute_node_activation_service.7"), 409);
        if (version > 0) {
            var prior = nodes.readRevision(row.getNodeKey(), version);
            if (!row.getNodeKey().equals(current.getString("nodeKey"))
                    || prior == null
                    || !ComputeWorkerClient.digest(JSON.parseObject(prior.getDraftConfigJson()))
                            .equals(current.getString("configurationDigest")))
                throw new ServiceException(
                        Messages.get("error.application_core.compute.compute_node_activation_service.8"), 409);
        }
        var payload = Map.of(
                "nodeKey",
                row.getNodeKey(),
                "configVersion",
                row.getRevision(),
                "expectedVersion",
                version,
                "configuration",
                config);
        var receipt = worker.call(
                config.endpoint(),
                row.getDraftWorkerId(),
                secret,
                "/v1/configuration/apply",
                payload,
                config.tlsCaPem());
        if (!row.getNodeKey().equals(receipt.getString("nodeKey"))
                || receipt.getLongValue("configVersion") != row.getRevision()
                || !ComputeWorkerClient.digest(config).equals(receipt.getString("configurationDigest")))
            throw new ServiceException(
                    Messages.get("error.application_core.compute.compute_node_activation_service.9"), 502);
        return transactions.execute(status -> {
            var currentRow = nodes.lock(row.getNodeKey());
            if (currentRow == null
                    || !Objects.equals(row.getRevision(), currentRow.getRevision())
                    || !Objects.equals(row.getState(), currentRow.getState())
                    || !Objects.equals(row.getHealthGeneration(), currentRow.getHealthGeneration()))
                throw new ServiceException(
                        Messages.get("error.application_core.compute.compute_node_activation_service.10"), 409);
            currentRow.setActiveConfigJson(row.getDraftConfigJson());
            currentRow.setActiveRevision(row.getRevision());
            currentRow.setState("MAINTENANCE".equals(row.getState()) ? "MAINTENANCE" : "ACTIVE");
            currentRow.setHealthJson(null);
            currentRow.setHealthCheckedAt(null);
            currentRow.setHealthStatus("UNCHECKED");
            currentRow.setHealthGeneration(Objects.requireNonNullElse(currentRow.getHealthGeneration(), 0L) + 1);
            currentRow.setUpdateBy(actor);
            currentRow.setUpdateTime(new Date());
            nodes.updateById(currentRow);
            return configurations.view(currentRow);
        });
    }
}
