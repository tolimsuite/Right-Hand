package cn.tolim.righthand.application.core.skill.runtime;

import cn.tolim.righthand.application.core.assistant.effect.VerifiedRuntimeToolEffect;
import cn.tolim.righthand.application.core.assistant.service.AssistantToolReceiptProjector;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SkillDraftReceiptContextProjector implements AssistantToolReceiptProjector {
    private final SkillDraftTargetWriteCompletionVerifier currentDraft;

    @Override
    public Set<String> supportedToolCodes() {
        return cn.tolim.righthand.application.core.runtime.assistant.NativeSkillAuthoringContract.proposalToolCodes();
    }

    @Override
    public JSONObject projectCurrentReceipt(VerifiedRuntimeToolEffect effect) {
        currentDraft.requireCurrentWrite(effect);
        JSONObject output = JSON.parseObject(effect.outputJson());
        JSONObject receipt = new JSONObject();
        receipt.put("receiptKind", "PRIVATE_SKILL_DRAFT");
        receipt.put("skillId", String.valueOf(output.getLong("skillId")));
        receipt.put("draftId", String.valueOf(output.getLong("draftId")));
        receipt.put("creatorSkillVersionId", String.valueOf(output.getLong("creatorSkillVersionId")));
        for (String field : List.of(
                "draftDigest",
                "visibility",
                "status",
                "published",
                "sourceMode",
                "creatorPackageDigest",
                "creatorMasterDigest",
                "creatorBranchPath",
                "creatorBranchDigest")) {
            if (output.containsKey(field)) receipt.put(field, output.get(field));
        }
        return receipt;
    }
}
