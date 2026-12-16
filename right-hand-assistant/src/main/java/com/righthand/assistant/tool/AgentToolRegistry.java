package com.righthand.assistant.tool;

import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class AgentToolRegistry {
    private final Map<String, AgentTool> tools;

    public AgentToolRegistry(List<AgentTool> tools) {
        Map<String, AgentTool> registered = new LinkedHashMap<>();
        tools.stream()
                .sorted(Comparator.comparing(AgentTool::name))
                .forEach(tool -> {
                    if (registered.putIfAbsent(tool.name(), tool) != null) {
                        throw new IllegalStateException("Duplicate assistant tool name: " + tool.name());
                    }
                });
        this.tools = Collections.unmodifiableMap(registered);
    }

    public Optional<AgentTool> find(String name) {
        return Optional.ofNullable(tools.get(name));
    }

    public List<AgentTool> all() {
        return List.copyOf(tools.values());
    }
}
