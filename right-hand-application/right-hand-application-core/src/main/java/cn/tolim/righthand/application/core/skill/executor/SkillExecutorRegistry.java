package cn.tolim.righthand.application.core.skill.executor;

import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class SkillExecutorRegistry {
    private final Map<String, SkillExecutor> executors;

    public SkillExecutorRegistry(List<SkillExecutor> values) {
        this.executors = values.stream()
                .collect(Collectors.toUnmodifiableMap(
                        value -> value.executorType().toUpperCase(Locale.ROOT), Function.identity()));
    }

    public SkillExecutor getRequired(String type) {
        SkillExecutor executor = type == null ? null : executors.get(type.toUpperCase(Locale.ROOT));
        if (executor == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.assistant.assistant_loop_executor_registry.1"));
        }
        return executor;
    }
}
