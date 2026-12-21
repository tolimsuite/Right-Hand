package cn.tolim.righthand.application.core.compute;

import cn.tolim.righthand.support.i18n.Messages;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class ComputeResourcePolicy {
    private ComputeResourcePolicy() {}

    public record Resources(long cpuMillis, long memoryBytes, long scratchBytes) {
        public Resources {
            if (cpuMillis < 0 || memoryBytes < 0 || scratchBytes < 0)
                throw new IllegalArgumentException(
                        Messages.get("error.application_core.compute.compute_resource_policy.1"));
        }

        public Resources plus(Resources other) {
            return new Resources(
                    Math.addExact(cpuMillis, other.cpuMillis),
                    Math.addExact(memoryBytes, other.memoryBytes),
                    Math.addExact(scratchBytes, other.scratchBytes));
        }

        public boolean accommodates(Resources other) {
            return cpuMillis >= other.cpuMillis
                    && memoryBytes >= other.memoryBytes
                    && scratchBytes >= other.scratchBytes;
        }
    }

    public record Limits(
            int maxConcurrent,
            Map<String, Integer> engineConcurrent,
            Map<String, Integer> taskConcurrent,
            Resources capacity,
            long minimumFreeBytes) {
        public Limits {
            if (maxConcurrent < 1 || maxConcurrent > 10000)
                throw new IllegalArgumentException(
                        Messages.get("error.application_core.compute.compute_resource_policy.2"));
            Objects.requireNonNull(capacity, "资源额度不能为空");
            if (capacity.cpuMillis == 0
                    || capacity.memoryBytes == 0
                    || capacity.scratchBytes == 0
                    || minimumFreeBytes < 0)
                throw new IllegalArgumentException(
                        Messages.get("error.application_core.compute.compute_resource_policy.3"));
            engineConcurrent = validateLimits(engineConcurrent, maxConcurrent);
            taskConcurrent = validateLimits(taskConcurrent, maxConcurrent);
        }
    }

    public record Occupancy(int total, Map<String, Integer> engines, Map<String, Integer> tasks, Resources reserved) {
        public Occupancy {
            if (total < 0)
                throw new IllegalArgumentException(
                        Messages.get("error.application_core.compute.compute_resource_policy.4"));
            Objects.requireNonNull(reserved);
            engines = Map.copyOf(engines);
            tasks = Map.copyOf(tasks);
            if (engines.values().stream().anyMatch(v -> v < 0 || v > total)
                    || tasks.values().stream().anyMatch(v -> v < 0 || v > total)
                    || engines.values().stream().mapToLong(Integer::longValue).sum() != total
                    || tasks.values().stream().mapToLong(Integer::longValue).sum() != total)
                throw new IllegalArgumentException(
                        Messages.get("error.application_core.compute.compute_resource_policy.5"));
        }
    }

    public record Request(String engine, String taskKind, Resources resources) {
        public Request {
            key(engine);
            key(taskKind);
            Objects.requireNonNull(resources);
            if (resources.cpuMillis == 0 || resources.memoryBytes == 0 || resources.scratchBytes == 0)
                throw new IllegalArgumentException(
                        Messages.get("error.application_core.compute.compute_resource_policy.6"));
        }
    }

    public enum Decision {
        ACCEPT,
        NODE_UNAVAILABLE,
        ENGINE_UNAVAILABLE,
        TOTAL_CONCURRENCY,
        ENGINE_CONCURRENCY,
        TASK_CONCURRENCY,
        RESOURCE_CAPACITY,
        DISK_RESERVE
    }

    public static Decision assess(
            Limits limits,
            Occupancy occupied,
            Request request,
            boolean accepting,
            Set<String> availableEngines,
            long freeDiskBytes) {
        if (!accepting) return Decision.NODE_UNAVAILABLE;
        if (!availableEngines.contains(request.engine)) return Decision.ENGINE_UNAVAILABLE;
        if (occupied.total >= limits.maxConcurrent) return Decision.TOTAL_CONCURRENCY;
        if (occupied.engines.getOrDefault(request.engine, 0)
                >= limits.engineConcurrent.getOrDefault(request.engine, limits.maxConcurrent))
            return Decision.ENGINE_CONCURRENCY;
        if (occupied.tasks.getOrDefault(request.taskKind, 0)
                >= limits.taskConcurrent.getOrDefault(request.taskKind, limits.maxConcurrent))
            return Decision.TASK_CONCURRENCY;
        Resources total;
        try {
            total = occupied.reserved.plus(request.resources);
        } catch (ArithmeticException overflow) {
            return Decision.RESOURCE_CAPACITY;
        }
        if (!limits.capacity.accommodates(total)) return Decision.RESOURCE_CAPACITY;
        if (freeDiskBytes < limits.minimumFreeBytes || total.scratchBytes > freeDiskBytes - limits.minimumFreeBytes)
            return Decision.DISK_RESERVE;
        return Decision.ACCEPT;
    }

    private static Map<String, Integer> validateLimits(Map<String, Integer> values, int total) {
        if (values == null || values.size() > 100)
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.compute.compute_resource_policy.7"));
        values.forEach((name, count) -> {
            key(name);
            if (count == null || count < 0 || count > total)
                throw new IllegalArgumentException(
                        Messages.get("error.application_core.compute.compute_resource_policy.8"));
        });
        return Map.copyOf(values);
    }

    public static void key(String value) {
        if (value == null || !value.matches("[A-Za-z0-9][A-Za-z0-9_.-]{0,99}"))
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.compute.compute_resource_policy.9"));
    }
}
