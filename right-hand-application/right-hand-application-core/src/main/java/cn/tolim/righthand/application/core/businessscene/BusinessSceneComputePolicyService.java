package cn.tolim.righthand.application.core.businessscene;

import cn.tolim.righthand.application.core.businessscene.mapper.RightHandBusinessEntrypointMapper;
import cn.tolim.righthand.application.core.compute.*;
import cn.tolim.righthand.application.core.compute.domain.RightHandComputeNode;
import cn.tolim.righthand.application.core.compute.mapper.RightHandComputeNodeMapper;
import cn.tolim.righthand.application.core.system.mapper.SysConfigMapper;
import cn.tolim.righthand.communal.constant.CacheConstants;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.core.domain.SysConfig;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class BusinessSceneComputePolicyService {
    private final SysConfigMapper settings;
    private final RightHandComputeNodeMapper nodes;
    private final RightHandBusinessEntrypointMapper scenes;
    private final RedisCache cache;

    public BusinessSceneComputePolicyService(
            SysConfigMapper settings,
            RightHandComputeNodeMapper nodes,
            RightHandBusinessEntrypointMapper scenes,
            RedisCache cache) {
        this.settings = settings;
        this.nodes = nodes;
        this.scenes = scenes;
        this.cache = cache;
    }

    public static String settingKey(String scene) {
        ComputeResourcePolicy.key(scene);
        return "right-hand.compute.scene." + scene + ".pool";
    }

    public record Pool(String code, int enabledNodes, Set<String> engines) {}

    public record View(String sceneCode, String poolCode, String revision, List<Pool> pools) {}

    public record Save(String sceneCode, String poolCode, String expectedRevision) {}

    private SysConfig stored(String scene) {
        var query = new SysConfig();
        query.setConfigKey(settingKey(scene));
        return settings.selectConfig(query);
    }

    private static String value(SysConfig row) {
        return row == null || row.getConfigValue() == null ? "" : row.getConfigValue();
    }

    public String configuredPool(String scene) {
        return value(stored(scene));
    }

    public boolean managed(String scene) {
        return stored(scene) != null;
    }

    private void invalidateAfterCommit(String key) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                cache.deleteObject(CacheConstants.SYS_CONFIG_KEY + key);
            }
        });
    }

    private static String revision(String scene, String pool) {
        return ComputeWorkerClient.digest(Map.of("scene", scene, "pool", pool));
    }

    public View read(String scene) {
        String selected = configuredPool(scene);
        var pools = new TreeMap<String, List<RightHandComputeNode>>();
        var eligible = nodes.selectList(Wrappers.<RightHandComputeNode>lambdaQuery()
                .select(RightHandComputeNode::getPoolCode, RightHandComputeNode::getActiveConfigJson)
                .isNotNull(RightHandComputeNode::getActiveRevision)
                .in(RightHandComputeNode::getState, List.of("ACTIVE", "MAINTENANCE"))
                .last("LIMIT 1000"));
        eligible.forEach(node -> pools.computeIfAbsent(node.getPoolCode(), key -> new ArrayList<>())
                .add(node));
        return new View(
                scene,
                selected,
                revision(scene, selected),
                pools.entrySet().stream()
                        .map(entry -> {
                            var engines = new TreeSet<String>();
                            for (var node : entry.getValue())
                                engines.addAll(com.alibaba
                                        .fastjson2
                                        .JSON
                                        .parseObject(node.getActiveConfigJson(), ComputeNodeConfiguration.class)
                                        .engines());
                            return new Pool(entry.getKey(), entry.getValue().size(), engines);
                        })
                        .toList());
    }

    @Transactional(rollbackFor = Exception.class)
    public View save(Save input, String actor) {
        if (input == null || input.poolCode() == null)
            throw new ServiceException(
                    Messages.get("error.application_core.businessscene.business_scene_compute_policy_service.1"), 400);
        String key = settingKey(input.sceneCode());
        if (scenes.lockScene(input.sceneCode()) == null)
            throw new ServiceException(
                    Messages.get("error.application_core.businessscene.business_scene_compute_policy_service.2"), 404);
        if (!input.poolCode().isEmpty()) ComputeResourcePolicy.key(input.poolCode());
        SysConfig prior = stored(input.sceneCode());
        String current = value(prior);
        if (!Objects.equals(input.expectedRevision(), revision(input.sceneCode(), current))) {
            if (current.equals(input.poolCode())) {
                invalidateAfterCommit(key);
                return read(input.sceneCode());
            }
            throw new ServiceException(
                    Messages.get("error.application_core.businessscene.business_scene_compute_policy_service.3"), 409);
        }
        if (!input.poolCode().isEmpty()
                && read(input.sceneCode()).pools().stream()
                        .noneMatch(pool -> pool.code().equals(input.poolCode())))
            throw new ServiceException(
                    Messages.get("error.application_core.businessscene.business_scene_compute_policy_service.4"), 409);
        if (!current.equals(input.poolCode())) {
            if (prior == null) {
                prior = new SysConfig();
                prior.setConfigKey(key);
                prior.setConfigName("业务计算资源池：" + input.sceneCode());
                prior.setConfigType("N");
                prior.setCreateBy(actor);
                prior.setConfigValue(input.poolCode());
                settings.insertConfig(prior);
            } else {
                if (scenes.writeParameterValue(prior.getConfigId(), key, input.poolCode(), actor) != 1)
                    throw new ServiceException(
                            Messages.get(
                                    "error.application_core.businessscene.business_scene_compute_policy_service.5"),
                            409);
            }
        }
        invalidateAfterCommit(key);
        return read(input.sceneCode());
    }
}
