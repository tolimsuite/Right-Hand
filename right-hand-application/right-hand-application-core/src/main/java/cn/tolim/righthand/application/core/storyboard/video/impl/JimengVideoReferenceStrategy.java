package cn.tolim.righthand.application.core.storyboard.video.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.constants.JimengConstants;
import cn.tolim.righthand.application.core.storyboard.video.AbstractVideoReferenceStrategy;
import cn.tolim.righthand.application.core.storyboard.video.ResolvedReference;
import cn.tolim.righthand.application.core.storyboard.video.VideoReferenceContext;
import cn.tolim.righthand.application.core.storyboard.video.VideoReferencePlan;
import cn.tolim.righthand.support.i18n.Messages;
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
            log.info(Messages.get(
                    "log.application_core.storyboard.video.impl.jimeng_video_reference_strategy.1",
                    ctx.getReferences().size()));
        }
        return VideoReferencePlan.of(finalPrompt, urls, firstFrame);
    }
}
