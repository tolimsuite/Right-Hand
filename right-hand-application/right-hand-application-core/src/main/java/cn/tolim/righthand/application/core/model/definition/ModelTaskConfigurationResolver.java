package cn.tolim.righthand.application.core.model.definition;

import cn.tolim.righthand.application.core.compose.ComposeConstants;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.domain.model.ModelInvocationModes;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.application.core.tokendance.credential.TokenDanceCredentialStore;
import cn.tolim.righthand.application.core.tokendance.credential.TokenDanceTaskRouteSnapshot;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import com.alibaba.fastjson2.JSON;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ModelTaskConfigurationResolver {
    private final IAiModelConfigService configurations;
    private final TokenDanceCredentialStore tokenDanceCredentials;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.relay.OfficialRelayService officialRelay;

    public AiModelConfigVo resolve(RightHandMediaTask task) {
        if (task == null || task.getModelName() == null) return null;
        String snapshot = task.getProviderRouteSnapshotJson();
        if (ModelTaskRouteSnapshot.supports(snapshot)) {
            var route = JSON.parseObject(snapshot);
            Long modelId = route.getLong("id");
            Long relayCredentialId = route.getLong("officialRelayCredentialId");
            if (relayCredentialId != null) {
                return ModelTaskRouteSnapshot.restore(
                        snapshot, officialRelay.taskCredentials(relayCredentialId, modelId));
            }
            Long revision = route.getLong("dedicatedConnectionRevision");
            return ModelTaskRouteSnapshot.restore(
                    snapshot,
                    revision == null
                            ? configurations.selectTaskCredentials(modelId, task.getModelName(), task.getUserId())
                            : configurations.selectDedicatedTaskCredentials(modelId, task.getModelName(), revision));
        }
        if (snapshot != null && !snapshot.isBlank())
            return TokenDanceTaskRouteSnapshot.restore(snapshot, tokenDanceCredentials);
        if (ComposeConstants.MEDIA_TYPE_COMPOSE.equals(task.getMediaType()))
            return configurations.selectByModelCode(task.getModelName());
        return configurations.selectByModelCodeForUser(task.getModelName(), task.getUserId());
    }

    public AiModelConfigVo resolveForQuery(RightHandMediaTask task) {
        if (task == null || !ModelTaskRouteSnapshot.supports(task.getProviderRouteSnapshotJson())) {
            return resolve(task);
        }
        var snapshot = JSON.parseObject(task.getProviderRouteSnapshotJson());
        Long modelId = snapshot.getLong("id");
        if (snapshot.getLong("dedicatedConnectionRevision") != null) return resolve(task);
        Long relayCredentialId = snapshot.getLong("officialRelayCredentialId");
        String capabilityCode = snapshot.getString("capabilityCode");
        String bindingCode = snapshot.getString("bindingCode");
        AiModelConfigVo current = relayCredentialId != null
                ? officialRelay.taskQueryCredentials(relayCredentialId, modelId, capabilityCode, bindingCode)
                : (capabilityCode == null || capabilityCode.isBlank()) && (bindingCode == null || bindingCode.isBlank())
                        ? configurations.selectTaskCredentials(modelId, task.getModelName(), task.getUserId())
                        : configurations.selectTaskCredentials(
                                modelId, task.getModelName(), task.getUserId(), capabilityCode, bindingCode);
        String currentQueryPath = current == null ? null : current.getTaskQuerySuffix();
        boolean sameProtocol = current != null
                && task.getProtocol() != null
                && Objects.equals(task.getProtocol(), current.getProtocol());
        AiModelConfigVo restored = ModelTaskRouteSnapshot.restore(task.getProviderRouteSnapshotJson(), current);
        if (ModelInvocationModes.isHeart(restored.getInvocationMode())) {
            return restored;
        }
        if (sameProtocol && currentQueryPath != null && !currentQueryPath.isBlank()) {
            restored.setTaskQuerySuffix(ProviderEndpointUtils.normalizeTaskQueryTemplate(currentQueryPath));
        }
        return restored;
    }
}
