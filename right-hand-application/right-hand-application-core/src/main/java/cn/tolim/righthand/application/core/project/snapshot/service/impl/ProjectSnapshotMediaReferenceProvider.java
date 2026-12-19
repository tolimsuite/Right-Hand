package cn.tolim.righthand.application.core.project.snapshot.service.impl;

import cn.tolim.righthand.application.core.media.cleanup.IAdditionalMediaReferenceProvider;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.project.snapshot.domain.RightHandProjectPublishSnapshotMedia;
import cn.tolim.righthand.application.core.project.snapshot.mapper.RightHandProjectPublishSnapshotMediaMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ProjectSnapshotMediaReferenceProvider implements IAdditionalMediaReferenceProvider {
    private final RightHandProjectPublishSnapshotMediaMapper mediaMapper;
    private final IRightHandComicProjectService projectService;

    @Override
    public Set<String> findReferenced(Collection<String> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            return Set.of();
        }
        List<RightHandProjectPublishSnapshotMedia> references =
                mediaMapper.selectList(Wrappers.<RightHandProjectPublishSnapshotMedia>lambdaQuery()
                        .select(
                                RightHandProjectPublishSnapshotMedia::getSnapshotId,
                                RightHandProjectPublishSnapshotMedia::getMediaUrl)
                        .in(RightHandProjectPublishSnapshotMedia::getMediaUrl, candidates));
        Set<Long> snapshotIds = new LinkedHashSet<>();
        references.forEach(row -> snapshotIds.add(row.getSnapshotId()));
        snapshotIds.remove(null);
        if (snapshotIds.isEmpty()) {
            return Set.of();
        }
        Set<Long> activeSnapshotIds = new LinkedHashSet<>();
        projectService
                .list(Wrappers.<RightHandComicProject>lambdaQuery()
                        .select(
                                RightHandComicProject::getPublishedSnapshotId,
                                RightHandComicProject::getSourceSnapshotId)
                        .eq(RightHandComicProject::getDelFlag, "0")
                        .and(wrapper -> wrapper.in(RightHandComicProject::getPublishedSnapshotId, snapshotIds)
                                .or()
                                .in(RightHandComicProject::getSourceSnapshotId, snapshotIds)))
                .forEach(row -> {
                    activeSnapshotIds.add(row.getPublishedSnapshotId());
                    activeSnapshotIds.add(row.getSourceSnapshotId());
                });
        activeSnapshotIds.remove(null);
        Set<String> result = new LinkedHashSet<>();
        references.stream()
                .filter(row -> activeSnapshotIds.contains(row.getSnapshotId()))
                .map(RightHandProjectPublishSnapshotMedia::getMediaUrl)
                .forEach(result::add);
        return result;
    }
}
