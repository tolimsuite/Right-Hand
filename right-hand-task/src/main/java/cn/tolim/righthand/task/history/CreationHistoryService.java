package cn.tolim.righthand.task.history;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.domain.task.TaskSearchCriteria;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

public final class CreationHistoryService {

    public static final int MAX_LIMIT = 100;

    private static final int SUMMARY_LENGTH = 160;

    private final TaskRepository taskRepository;
    private final AssetRepository assetRepository;

    public CreationHistoryService(TaskRepository taskRepository, AssetRepository assetRepository) {
        this.taskRepository = Validate.notNull(taskRepository, "taskRepository");
        this.assetRepository = Validate.notNull(assetRepository, "assetRepository");
    }

    public List<CreationHistoryEntry> timeline(Id canvasId, int limit) {
        Validate.notNull(canvasId, "canvasId");
        Validate.range(limit, "limit", 1, MAX_LIMIT);
        List<CreationHistoryEntry> entries = new ArrayList<>(taskEntries(canvasId, limit));
        entries.addAll(assetEntries(canvasId));
        return entries.stream()
                .sorted(Comparator.comparing(CreationHistoryEntry::at).reversed()
                        .thenComparing(CreationHistoryEntry::type)
                        .thenComparing(CreationHistoryEntry::refId))
                .limit(limit)
                .toList();
    }

    private List<CreationHistoryEntry> taskEntries(Id canvasId, int limit) {
        List<Task> tasks = taskRepository.search(new TaskSearchCriteria(canvasId, Set.of(), null, null),
                PageRequest.firstPage(limit)).items();
        return tasks.stream()
                .map(task -> new CreationHistoryEntry(CreationHistoryType.TASK, task.createdAt(),
                        task.taskId().value(), summarize(task.prompt())))
                .toList();
    }

    private List<CreationHistoryEntry> assetEntries(Id canvasId) {
        return assetRepository.findByCanvas(canvasId).stream()
                .map(asset -> new CreationHistoryEntry(CreationHistoryType.ASSET, asset.createdAt(),
                        asset.assetId().value(), asset.mediaType()))
                .toList();
    }

    private static String summarize(String prompt) {
        return prompt.length() <= SUMMARY_LENGTH ? prompt : prompt.substring(0, SUMMARY_LENGTH);
    }
}
