package cn.tolim.righthand.consumer.model.requestlog;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.model.requestlog.ModelRequestLogCapture;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

@Aspect
@Component
public class ModelRequestLogAspect {
    private final ModelRequestLogCapture capture;

    public ModelRequestLogAspect(ModelRequestLogCapture capture) {
        this.capture = capture;
    }

    @Around("(execution(public * cn.tolim.righthand.application.core.media.provider.ImageProviderClient+.submit(..)) "
            + "|| execution(public * cn.tolim.righthand.application.core.media.provider.ImageProviderClient+.query(..)) "
            + "|| execution(public * cn.tolim.righthand.application.core.media.provider.VideoProviderClient+.submit(..)) "
            + "|| execution(public * cn.tolim.righthand.application.core.media.provider.VideoProviderClient+.query(..)) "
            + "|| execution(public * cn.tolim.righthand.application.core.media.provider.AudioProviderClient+.submit(..)) "
            + "|| execution(public * cn.tolim.righthand.application.core.media.provider.AudioProviderClient+.query(..)) "
            + "|| execution(public * cn.tolim.righthand.application.core.media.provider.TextProviderClient+.submit(..)) "
            + "|| execution(public * cn.tolim.righthand.application.core.media.provider.TextProviderClient+.chatSync(..)) "
            + "|| execution(public * cn.tolim.righthand.application.core.media.provider.TextProviderClient+.streamChat(..))) "
            + "&& args(config,request,..)")
    public Object provider(ProceedingJoinPoint call, AiModelConfigVo config, Object request) throws Throwable {
        String name = call.getSignature().getName();
        var entry = capture.open(config, name, request);
        if (entry == null) return call.proceed();
        Object result = null;
        Throwable failure = null;
        try {
            result = call.proceed();
            return result;
        } catch (Throwable problem) {
            failure = problem;
            throw problem;
        } finally {
            entry.finish(result, failure);
        }
    }
}
