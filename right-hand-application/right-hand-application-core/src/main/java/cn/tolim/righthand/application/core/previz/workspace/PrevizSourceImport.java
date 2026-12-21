package cn.tolim.righthand.application.core.previz.workspace;

import cn.tolim.righthand.support.i18n.Messages;
import java.io.IOException;
import java.util.*;

public final class PrevizSourceImport {
    private PrevizSourceImport() {}

    public static Map<String, byte[]> prepare(
            PrevizWorkspaceFiles files,
            PrevizSourceStore sources,
            Long actor,
            String project,
            String workspaceVersion,
            String sourceVersion,
            Map<String, String> paths)
            throws IOException {
        if (workspaceVersion == null
                || !workspaceVersion.matches("[a-f0-9]{64}")
                || paths == null
                || paths.isEmpty()
                || paths.size() > 50)
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.previz.workspace.previz_source_import.1"));
        Map<String, byte[]> result = new TreeMap<>();
        if (sourceVersion != null) result.putAll(sources.read(actor, project, sourceVersion));
        Set<String> targets = new HashSet<>();
        long total = result.values().stream().mapToLong(v -> v.length).sum();
        for (var entry : paths.entrySet()) {
            String target = entry.getValue();
            if (target == null || target.isBlank() || !targets.add(target.toLowerCase(Locale.ROOT)))
                throw new IllegalArgumentException(
                        Messages.get("error.application_core.previz.workspace.previz_source_import.2"));
            byte[] bytes = files.readBytes(actor, project, workspaceVersion, entry.getKey());
            if (bytes.length > sources.maximumFileBytes())
                throw new IllegalArgumentException(
                        Messages.get("error.application_core.previz.workspace.previz_source_import.3"));
            byte[] previous = result.get(target);
            total += bytes.length - (previous == null ? 0 : previous.length);
            if (total > 8L * 1024 * 1024)
                throw new IllegalArgumentException(
                        Messages.get("error.application_core.previz.workspace.previz_source_import.4"));
            result.put(target, bytes);
        }
        return Collections.unmodifiableMap(PrevizSourceStore.validateFiles(result));
    }
}
