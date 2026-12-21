package cn.tolim.righthand.application.core.runtime.assistant;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class AssistantLoopExecutorRegistry {
    private final List<AssistantLoopExecutor> executors;

    @Autowired
    public AssistantLoopExecutorRegistry(@Autowired(required = false) List<AssistantLoopExecutor> executors) {
        this.executors = executors == null ? Collections.emptyList() : executors;
    }

    public boolean isAvailable(String protocolVersion) {
        return matching(protocolVersion).size() == 1;
    }

    public AssistantLoopExecutor require(String protocolVersion) {
        List<AssistantLoopExecutor> matching = matching(protocolVersion);
        if (matching.size() != 1) {
            log.info(Messages.get(
                    "log.application_core.runtime.assistant.assistant_loop_executor_registry.1",
                    protocolVersion,
                    matching.size()));
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.assistant.assistant_loop_executor_registry.1"));
        }
        return matching.get(0);
    }

    private List<AssistantLoopExecutor> matching(String protocolVersion) {
        if (StrUtil.isBlank(protocolVersion)) return Collections.emptyList();
        return executors.stream()
                .filter(executor -> protocolVersion.equals(executor.supportedProtocolVersion()))
                .collect(Collectors.toList());
    }
}
