package cn.tolim.righthand.application.core.media.reference;

import cn.tolim.righthand.application.core.media.reference.impl.DefaultImageReferenceRenderStrategy;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class ImageReferenceRenderPlanner {
    @Autowired
    private List<ImageReferenceRenderStrategy> strategies;

    @Autowired
    private DefaultImageReferenceRenderStrategy defaultStrategy;

    public ImageReferenceRenderPlan plan(ImageReferenceRenderContext ctx) {
        String providerCode = ctx.getProviderCode();
        ImageReferenceRenderStrategy chosen = defaultStrategy;
        for (ImageReferenceRenderStrategy s : strategies) {
            if (s == defaultStrategy) {
                continue;
            }
            if (s.supportsProviderCode(providerCode)) {
                if (chosen != defaultStrategy) {
                    log.warn(
                            "图片参考渲染策略冲突: providerCode={} 同时被 {} 与 {} 认领, 采用首个",
                            providerCode,
                            chosen.getClass().getSimpleName(),
                            s.getClass().getSimpleName());
                    break;
                }
                chosen = s;
            }
        }
        log.info(
                "图片参考渲染策略路由: providerCode={}, strategy={}",
                providerCode,
                chosen.getClass().getSimpleName());
        return chosen.render(ctx);
    }
}
