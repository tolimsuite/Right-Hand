package cn.tolim.righthand.application.core.storyboard.video;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class VideoReferencePlanner {
    private final List<VideoReferenceStrategy> strategies;

    public VideoReferencePlanner(List<VideoReferenceStrategy> strategies) {
        this.strategies = strategies;
    }

    public VideoReferencePlan plan(VideoReferenceContext ctx) {
        VideoReferenceStrategy strategy = resolveStrategy(ctx.getModelConfig());
        return strategy.assemble(ctx);
    }

    private VideoReferenceStrategy resolveStrategy(AiModelConfigVo modelConfig) {
        String providerCode = modelConfig == null ? null : modelConfig.getProviderCode();
        String protocol = modelConfig == null ? null : modelConfig.getProtocol();
        List<VideoReferenceStrategy> hit = strategies.stream()
                .filter(s -> !s.isDefault())
                .filter(s -> s.supportsModelConfig(modelConfig))
                .toList();
        if (hit.size() == 1) {
            return hit.get(0);
        }
        if (hit.size() > 1) {
            log.error(Messages.get(
                    "log.application_core.storyboard.video.video_reference_planner.1",
                    providerCode,
                    protocol,
                    hit.size()));
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.account_update_service_impl.1"));
        }
        log.info(Messages.get(
                "log.application_core.storyboard.video.video_reference_planner.2", providerCode, protocol));
        return resolveDefault();
    }

    private VideoReferenceStrategy resolveDefault() {
        List<VideoReferenceStrategy> defaults =
                strategies.stream().filter(VideoReferenceStrategy::isDefault).toList();
        if (defaults.size() == 1) {
            return defaults.get(0);
        }
        log.error(Messages.get("log.application_core.storyboard.video.video_reference_planner.3", defaults.size()));
        throw new ServiceException(
                Messages.get("error.application_core.billing.service.impl.account_update_service_impl.1"));
    }
}
