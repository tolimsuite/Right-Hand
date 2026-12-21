package cn.tolim.righthand.application.core.assistant.creative.source;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicScript;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicScriptService;
import cn.tolim.righthand.application.core.script.helper.UserScriptContentHash;
import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import jakarta.annotation.Resource;
import java.io.StringReader;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class ScriptCreativeSourceProvider implements CreativeSourceProvider {
    @Resource
    private IRightHandComicScriptService scriptService;

    @Resource
    private IRightHandComicProjectService projectService;

    @Override
    public String sourceKind() {
        return "SCRIPT";
    }

    @Override
    public AuthorizedSource authorize(Long userId, String sourceObjectId, String requestedRevision) {
        Long scriptId;
        try {
            scriptId = Long.valueOf(sourceObjectId);
        } catch (RuntimeException error) {
            throw new IllegalArgumentException("Invalid script source id");
        }
        RightHandComicScript script = scriptService
                .list(Wrappers.<RightHandComicScript>lambdaQuery()
                        .select(
                                RightHandComicScript::getId,
                                RightHandComicScript::getProjectId,
                                RightHandComicScript::getEpisodeId,
                                RightHandComicScript::getUserId,
                                RightHandComicScript::getOriginalText,
                                RightHandComicScript::getComicVersion,
                                RightHandComicScript::getStatus)
                        .eq(RightHandComicScript::getId, scriptId)
                        .eq(RightHandComicScript::getUserId, userId)
                        .eq(RightHandComicScript::getDelFlag, "0")
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        RightHandComicProject project = script == null
                ? null
                : projectService
                        .list(Wrappers.<RightHandComicProject>lambdaQuery()
                                .select(RightHandComicProject::getId, RightHandComicProject::getUserId)
                                .eq(RightHandComicProject::getId, script.getProjectId())
                                .eq(RightHandComicProject::getUserId, userId)
                                .eq(RightHandComicProject::getDelFlag, "0")
                                .last("LIMIT 1"))
                        .stream()
                        .findFirst()
                        .orElse(null);
        if (script == null || project == null) throw new IllegalArgumentException("Script source is not accessible");
        String content = script.getOriginalText() == null ? "" : script.getOriginalText();
        String hash = UserScriptContentHash.calculate(content);
        String revision = revision(script, hash);
        if (StrUtil.isNotBlank(requestedRevision) && !revision.equals(requestedRevision)) {
            throw new IllegalArgumentException("Script source revision conflict");
        }
        Map<String, Object> locator = new LinkedHashMap<>();
        locator.put("scriptId", String.valueOf(script.getId()));
        locator.put("projectId", String.valueOf(script.getProjectId()));
        locator.put("episodeId", String.valueOf(script.getEpisodeId()));
        locator.put("comicVersion", script.getComicVersion());
        String scope = SecureUtil.sha256(
                "SCRIPT|" + userId + "|" + script.getProjectId() + "|" + script.getEpisodeId() + "|" + script.getId());
        return new AuthorizedSource(
                String.valueOf(script.getId()),
                revision,
                scope,
                JSON.toJSONString(locator),
                () -> new StringReader(content));
    }

    public static String revision(RightHandComicScript script, String hash) {
        return "script:" + script.getId() + ":v" + script.getComicVersion() + ":" + hash;
    }
}
