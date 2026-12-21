package cn.tolim.righthand.application.core.director.canvas;

import cn.tolim.righthand.application.core.canvas.publication.service.CanvasSceneRecordingPort;
import cn.tolim.righthand.application.core.director.mapper.DirectorTakeMapper;
import cn.tolim.righthand.application.core.director.mapper.DirectorTakeMapper.AppliedReference;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class CanvasDirectorRecordingReferences implements CanvasSceneRecordingPort {
    private static final int QUERY_BATCH_SIZE = 500;
    private final DirectorTakeMapper takes;

    @Override
    public void requireAppliedTakes(Long projectId, Long workspaceId, List<Reference> references) {
        if (references == null || references.isEmpty()) return;
        Set<Long> uniqueIds = new LinkedHashSet<>();
        for (Reference reference : references) {
            if (reference == null
                    || reference.takeId() == null
                    || reference.takeId() <= 0
                    || !Objects.equals(reference.clipId(), "take_" + reference.takeId())
                    || reference.sceneKey() == null
                    || reference.cameraId() == null) {
                reject(projectId, workspaceId);
            }
            uniqueIds.add(reference.takeId());
        }
        List<Long> ids = new ArrayList<>(uniqueIds);
        Map<Long, AppliedReference> authority = new HashMap<>();
        for (int offset = 0; offset < ids.size(); offset += QUERY_BATCH_SIZE) {
            List<Long> batch = ids.subList(offset, Math.min(ids.size(), offset + QUERY_BATCH_SIZE));
            for (AppliedReference row : takes.selectAppliedReferences(projectId, workspaceId, batch)) {
                authority.put(row.getTakeId(), row);
            }
        }
        for (Reference reference : references) {
            AppliedReference row = authority.get(reference.takeId());
            if (row == null
                    || !Objects.equals(row.getAppliedClipId(), reference.clipId())
                    || !Objects.equals(row.getSceneKey(), reference.sceneKey())
                    || !Objects.equals(row.getCameraKey(), reference.cameraId())) {
                reject(projectId, workspaceId);
            }
        }
    }

    private static void reject(Long projectId, Long workspaceId) {
        log.info(Messages.get(
                "log.application_core.director.canvas.canvas_director_recording_references.1", projectId, workspaceId));
        throw new ServiceException(
                Messages.get("error.application_core.director.canvas.canvas_director_recording_references.1"));
    }
}
