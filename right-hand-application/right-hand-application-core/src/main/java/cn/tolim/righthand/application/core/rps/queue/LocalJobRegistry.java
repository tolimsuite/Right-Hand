package cn.tolim.righthand.application.core.rps.queue;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
public class LocalJobRegistry {
    private final Map<Long, RegisteredJob> localJobs = new ConcurrentHashMap<>();

    private record RegisteredJob(String dispatchToken, Runnable runnable) {}

    public void register(Long taskId, String dispatchToken, Runnable job) {
        if (taskId != null && dispatchToken != null && !dispatchToken.isBlank() && job != null) {
            localJobs.put(taskId, new RegisteredJob(dispatchToken, job));
        }
    }

    public Runnable take(Long taskId, String dispatchToken) {
        if (taskId == null || dispatchToken == null || dispatchToken.isBlank()) {
            return null;
        }
        RegisteredJob registered = localJobs.get(taskId);
        if (registered == null || !Objects.equals(dispatchToken, registered.dispatchToken())) {
            return null;
        }
        return localJobs.remove(taskId, registered) ? registered.runnable() : null;
    }

    public void remove(Long taskId, String dispatchToken) {
        if (taskId != null && dispatchToken != null && !dispatchToken.isBlank()) {
            RegisteredJob registered = localJobs.get(taskId);
            if (registered != null && Objects.equals(dispatchToken, registered.dispatchToken())) {
                localJobs.remove(taskId, registered);
            }
        }
    }

    public boolean contains(Long taskId, String dispatchToken) {
        if (taskId == null || dispatchToken == null || dispatchToken.isBlank()) {
            return false;
        }
        RegisteredJob registered = localJobs.get(taskId);
        return registered != null && Objects.equals(dispatchToken, registered.dispatchToken());
    }
}
