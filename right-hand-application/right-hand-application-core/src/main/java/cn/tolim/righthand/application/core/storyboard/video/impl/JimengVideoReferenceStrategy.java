package cn.tolim.righthand.application.core.storyboard.video.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.constants.JimengConstants;
import cn.tolim.righthand.application.core.storyboard.video.AbstractVideoReferenceStrategy;
import cn.tolim.righthand.application.core.storyboard.video.ResolvedReference;
import cn.tolim.righthand.application.core.storyboard.video.VideoReferenceContext;
import cn.tolim.righthand.application.core.storyboard.video.VideoReferencePlan;
import java.util.Collections;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class JimengVideoReferenceStrategy extends AbstractVideoReferenceStrategy {
    @Override
    public boolean supportsProviderCode(String providerCode) {
        return providerCode != null && JimengConstants.PROVIDER_CODE.equalsIgnoreCase(providerCode.trim());
    }

    @Override
    public VideoReferencePlan assemble(VideoReferenceContext ctx) {
        String firstFrame = pickSingleFrame(ctx);

        ResolvedReference picked = pickSingleReference(ctx);
        java.util.List<ResolvedReference> pickedRefs =
                picked == null ? java.util.Collections.emptyList() : java.util.Collections.singletonList(picked);
        String finalPrompt =
                composePrompt(remapPromptForPicked(ctx.getVideoPrompt(), pickedRefs), null, ctx.getUserInputText());

        List<String> urls =
                StrUtil.isNotBlank(firstFrame) ? Collections.singletonList(firstFrame) : Collections.emptyList();

        if (ctx.getReferences().size() > 1) {
            log.info(
                    "即梦视频参考装配: 仅支持单首帧，本镜 {} 个引用素材已收敛为 1 张首帧",
                    ctx.getReferences().size());
        }
        return VideoReferencePlan.of(finalPrompt, urls, firstFrame);
    }
}
