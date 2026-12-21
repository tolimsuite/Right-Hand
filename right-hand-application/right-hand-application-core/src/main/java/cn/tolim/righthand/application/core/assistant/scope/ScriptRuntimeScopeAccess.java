package cn.tolim.righthand.application.core.assistant.scope;

import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.assistant.dto.AssistantRequests;
import cn.tolim.righthand.application.core.assistant.error.AssistantServiceException;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicScript;
import cn.tolim.righthand.application.core.platform.mapper.RightHandComicScriptMapper;
import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class ScriptRuntimeScopeAccess implements RuntimeScopeAccess {
    @Resource
    private RightHandComicScriptMapper scripts;

    @Override
    public boolean supports(String kind) {
        return "SCRIPT".equals(kind);
    }

    @Override
    public ResolvedContextRef resolvePinned(Long userId, AssistantRequests.ContextRef requested) {
        RightHandComicScript script = requireScript(userId, requested.getScriptId());
        String hash = SecureUtil.sha256(Objects.toString(script.getOriginalText(), ""));
        if (!Objects.equals(requested.getContentHash(), hash)
                || requested.getVersion() != null
                        && !Objects.equals(requested.getVersion(), String.valueOf(script.getComicVersion())))
            stale("SCRIPT_CONTENT_CHANGED");
        AssistantRequests.ContextRef resolved = resolved(script, requested);
        verifySelection(script, resolved.getSelection());
        return new ResolvedContextRef(resolved, contentRef(script, hash), "READ");
    }

    @Override
    public ResolvedContextRef resolveCurrent(Long userId, AssistantRequests.ContextRef identity) {
        RightHandComicScript script = requireScript(userId, identity.getScriptId());
        AssistantRequests.ContextRef resolved = resolved(script, identity);
        verifySelection(script, resolved.getSelection());
        return new ResolvedContextRef(resolved, contentRef(script, resolved.getContentHash()), "READ");
    }

    private RightHandComicScript requireScript(Long userId, Long scriptId) {
        RightHandComicScript script = scripts
                .selectList(new LambdaQueryWrapper<RightHandComicScript>()
                        .eq(RightHandComicScript::getId, scriptId)
                        .eq(RightHandComicScript::getUserId, userId)
                        .eq(RightHandComicScript::getDelFlag, "0")
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (script == null) stale("SCRIPT_UNAVAILABLE");
        return script;
    }

    private AssistantRequests.ContextRef resolved(RightHandComicScript script, AssistantRequests.ContextRef requested) {
        AssistantRequests.ContextRef result =
                JSON.parseObject(JSON.toJSONString(requested), AssistantRequests.ContextRef.class);
        result.setKind("SCRIPT");
        result.setScriptId(script.getId());
        result.setProjectId(script.getProjectId());
        result.setEpisodeId(script.getEpisodeId());
        result.setVersion(String.valueOf(script.getComicVersion()));
        result.setContentHash(SecureUtil.sha256(Objects.toString(script.getOriginalText(), "")));
        return result;
    }

    private void verifySelection(RightHandComicScript script, AssistantRequests.ScriptSelection selection) {
        if (selection == null) return;
        String text = Objects.toString(script.getOriginalText(), "");
        if (selection.getStart() == null
                || selection.getEnd() == null
                || selection.getStart() < 0
                || selection.getEnd() <= selection.getStart()
                || selection.getEnd() > text.length()
                || !Objects.equals(
                        selection.getSelectedTextHash(),
                        SecureUtil.sha256(text.substring(selection.getStart(), selection.getEnd()))))
            stale("SCRIPT_SELECTION_CHANGED");
    }

    private String contentRef(RightHandComicScript script, String hash) {
        return "script:" + script.getId() + ":" + script.getComicVersion() + ":" + hash;
    }

    private void stale(String reason) {
        throw new AssistantServiceException(
                HttpStatus.CONFLICT.value(),
                "ASSISTANT_CONTEXT_STALE",
                "\u811a\u672c\u4e0a\u4e0b\u6587\u5df2\u53d8\u66f4",
                reason);
    }
}
