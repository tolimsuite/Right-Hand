package cn.tolim.righthand.application.core.compute;

import cn.tolim.righthand.support.i18n.Messages;
import java.net.URI;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public record ComputeNodeConfiguration(
        String name,
        String endpoint,
        String poolCode,
        String credentialRef,
        Set<String> engines,
        ComputeResourcePolicy.Limits limits,
        int executionTimeoutSeconds,
        int queueLimit,
        String storageAlias,
        List<Slot> slots,
        String tlsCaPem) {
    public ComputeNodeConfiguration(
            String name,
            String endpoint,
            String poolCode,
            String credentialRef,
            Set<String> engines,
            ComputeResourcePolicy.Limits limits,
            int executionTimeoutSeconds,
            int queueLimit,
            String storageAlias,
            List<Slot> slots) {
        this(
                name,
                endpoint,
                poolCode,
                credentialRef,
                engines,
                limits,
                executionTimeoutSeconds,
                queueLimit,
                storageAlias,
                slots,
                null);
    }

    public record Slot(String engine, String taskKind, ComputeResourcePolicy.Resources resources, int timeoutSeconds) {
        public Slot {
            new ComputeResourcePolicy.Request(engine, taskKind, resources);
            if (timeoutSeconds < 1 || timeoutSeconds > 86400)
                throw new IllegalArgumentException(
                        Messages.get("error.application_core.compute.compute_node_configuration.1"));
        }
    }

    public ComputeNodeConfiguration(
            String name,
            String endpoint,
            String poolCode,
            String credentialRef,
            Set<String> engines,
            ComputeResourcePolicy.Limits limits,
            int executionTimeoutSeconds,
            int queueLimit,
            String storageAlias) {
        this(
                name,
                endpoint,
                poolCode,
                credentialRef,
                engines,
                limits,
                executionTimeoutSeconds,
                queueLimit,
                storageAlias,
                List.of());
    }

    public ComputeNodeConfiguration {
        tlsCaPem = ComputeTlsSupport.normalize(tlsCaPem);
        if (name == null || name.isBlank() || name.length() > 100)
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.compute.compute_node_configuration.2"));
        name = name.trim();
        ComputeResourcePolicy.key(poolCode);
        ComputeResourcePolicy.key(storageAlias);
        if (credentialRef != null && !credentialRef.isBlank()) ComputeResourcePolicy.key(credentialRef);
        else credentialRef = null;
        endpoint = normalizeEndpoint(endpoint);
        if (engines == null || engines.isEmpty() || engines.size() > 100)
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.compute.compute_node_configuration.3"));
        engines.forEach(ComputeResourcePolicy::key);
        engines = Set.copyOf(engines);
        if (limits == null || !engines.containsAll(limits.engineConcurrent().keySet()))
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.compute.compute_node_configuration.4"));
        if (executionTimeoutSeconds < 1 || executionTimeoutSeconds > 86400)
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.compute.compute_node_configuration.5"));
        if (queueLimit < 0 || queueLimit > 100000)
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.compute.compute_node_configuration.6"));
        slots = slots == null ? List.of() : List.copyOf(slots);
        if (slots.size() > 500)
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.compute.compute_node_configuration.7"));
        var identities = new HashSet<String>();
        for (var slot : slots) {
            if (!engines.contains(slot.engine()) || !identities.add(slot.engine() + "\0" + slot.taskKind()))
                throw new IllegalArgumentException(
                        Messages.get("error.application_core.compute.compute_node_configuration.8"));
            if (!limits.capacity().accommodates(slot.resources()))
                throw new IllegalArgumentException(
                        Messages.get("error.application_core.compute.compute_node_configuration.9"));
            if (slot.timeoutSeconds() > executionTimeoutSeconds)
                throw new IllegalArgumentException(
                        Messages.get("error.application_core.compute.compute_node_configuration.10"));
        }
    }

    public static String normalizeEndpoint(String endpoint) {
        if (endpoint == null || endpoint.length() > 500)
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.compute.compute_node_configuration.11"));
        URI uri;
        try {
            uri = URI.create(endpoint);
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.compute.compute_node_configuration.11"));
        }
        boolean local = Set.of("127.0.0.1", "[::1]").contains(uri.getHost() == null ? "" : uri.getHost());
        if (uri.getHost() == null
                || uri.getUserInfo() != null
                || uri.getQuery() != null
                || uri.getFragment() != null
                || uri.getPort() == 0
                || uri.getPort() > 65535
                || !("https".equals(uri.getScheme()) || local && "http".equals(uri.getScheme()))
                || !(uri.getPath().isEmpty() || "/".equals(uri.getPath())))
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.compute.compute_node_configuration.12"));
        return endpoint.endsWith("/") ? endpoint.substring(0, endpoint.length() - 1) : endpoint;
    }
}
