package cn.tolim.righthand.application.core.assistant.effect;

import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.assistant.dto.AssistantRequests;
import cn.tolim.righthand.application.core.assistant.vo.AssistantTargetViews;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicScript;
import cn.tolim.righthand.application.core.platform.mapper.RightHandComicScriptMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class ScriptArtifactAdoptionEffectProjector implements AssistantArtifactAdoptionEffectProjector {
    private static final Set<String> RECEIPT_KEYS = Set.of(
            "projectId", "episodeId", "scriptId", "comicVersion", "previousRevision", "targetRevision", "contentHash");
    private final RightHandComicScriptMapper scripts;

    public ScriptArtifactAdoptionEffectProjector(RightHandComicScriptMapper scripts) {
        this.scripts = scripts;
    }

    @Override
    public String targetKind() {
        return "SCRIPT";
    }

    @Override
    public AssistantTargetEffectProjection project(VerifiedArtifactAdoptionEffect effect) {
        if (effect == null || !targetKind().equals(effect.targetKind()) || effect.projectId() == null) invalid();
        JSONObject receipt;
        try {
            receipt = JSON.parseObject(effect.receiptJson());
        } catch (RuntimeException invalid) {
            receipt = null;
        }
        String projectId = requiredNonNegative(receipt, "projectId", false);
        String episodeId = requiredNonNegative(receipt, "episodeId", true);
        String scriptId = requiredNonNegative(receipt, "scriptId", false);
        String comicVersion = requiredNonNegative(receipt, "comicVersion", true);
        String contentHash = receipt == null ? null : receipt.getString("contentHash");
        String targetRevision = receipt == null ? null : receipt.getString("targetRevision");
        if (receipt == null
                || !RECEIPT_KEYS.equals(receipt.keySet())
                || !Objects.equals(String.valueOf(effect.projectId()), projectId)
                || !Objects.equals("project:" + projectId + ":episode:" + episodeId, effect.targetObjectId())
                || !Objects.equals(effect.expectedTargetRevision(), receipt.getString("previousRevision"))
                || !Objects.equals(effect.resultTargetRevision(), targetRevision)
                || contentHash == null
                || !contentHash.matches("[0-9a-f]{64}")
                || !Objects.equals("script:" + scriptId + ":v" + comicVersion + ":" + contentHash, targetRevision))
            invalid();

        RightHandComicScript persisted = scripts
                .selectList(new LambdaQueryWrapper<RightHandComicScript>()
                        .eq(RightHandComicScript::getId, Long.valueOf(scriptId))
                        .eq(RightHandComicScript::getUserId, effect.userId())
                        .eq(RightHandComicScript::getDelFlag, "0")
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (persisted == null
                || !Objects.equals(String.valueOf(persisted.getProjectId()), projectId)
                || !Objects.equals(String.valueOf(persisted.getEpisodeId()), episodeId)
                || !Objects.equals(String.valueOf(persisted.getComicVersion()), comicVersion)
                || !Objects.equals(SecureUtil.sha256(Objects.toString(persisted.getOriginalText(), "")), contentHash))
            invalid();

        AssistantTargetViews.TargetRef target = new AssistantTargetViews.TargetRef();
        target.setKind("SCRIPT");
        target.setProjectId(projectId);
        target.setEpisodeId(episodeId);
        target.setScriptId(scriptId);
        target.setVersion(comicVersion);
        target.setContentHash(contentHash);
        AssistantRequests.ContextRef identity = new AssistantRequests.ContextRef();
        identity.setKind("SCRIPT");
        identity.setProjectId(Long.valueOf(projectId));
        identity.setEpisodeId(Long.valueOf(episodeId));
        identity.setScriptId(Long.valueOf(scriptId));
        return new AssistantTargetEffectProjection("ADOPTED", target, identity);
    }

    private static String requiredNonNegative(JSONObject value, String field, boolean zeroAllowed) {
        String result = value == null ? null : value.getString(field);
        String pattern = zeroAllowed ? "(?:0|[1-9][0-9]{0,18})" : "[1-9][0-9]{0,18}";
        if (result == null || !result.matches(pattern)) invalid();
        try {
            Long.parseLong(result);
        } catch (NumberFormatException invalid) {
            invalid();
        }
        return result;
    }

    private static void invalid() {
        throw new ServiceException("Script adoption receipt is invalid");
    }
}
