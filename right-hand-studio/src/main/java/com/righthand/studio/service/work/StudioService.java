package com.righthand.studio.service.work;

import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.studio.entity.StudioEpisodeEntity;
import com.righthand.studio.entity.StudioStageDocumentEntity;
import com.righthand.studio.entity.StudioWorkEntity;
import com.righthand.studio.repository.StudioEpisodeRepository;
import com.righthand.studio.repository.StudioStageDocumentRepository;
import com.righthand.studio.repository.StudioWorkRepository;
import com.righthand.studio.service.episode.StudioEpisodeDetailView;
import com.righthand.studio.service.episode.StudioEpisodeReference;
import com.righthand.studio.service.episode.StudioEpisodeView;
import com.righthand.studio.service.stage.StudioStage;
import com.righthand.studio.service.stage.StudioStageSummaryView;
import com.righthand.studio.service.stage.StudioStageView;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.ForbiddenException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import com.righthand.support.pagination.PageValidator;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class StudioService {
    private static final int MAX_STAGE_CONTENT_LENGTH = 1_048_576;

    private final StudioWorkRepository workRepository;
    private final StudioEpisodeRepository episodeRepository;
    private final StudioStageDocumentRepository stageDocumentRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public StudioService(
            StudioWorkRepository workRepository,
            StudioEpisodeRepository episodeRepository,
            StudioStageDocumentRepository stageDocumentRepository,
            ObjectMapper objectMapper,
            Clock clock) {
        this.workRepository = workRepository;
        this.episodeRepository = episodeRepository;
        this.stageDocumentRepository = stageDocumentRepository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional
    public StudioWorkDetailView createWork(StudioWorkMetadata metadata, LocalPrincipal actor) {
        Instant now = clock.instant();
        StudioWorkEntity work = workRepository.save(new StudioWorkEntity(
                actor.id(),
                metadata.title().trim(),
                metadata.description(),
                metadata.genre(),
                metadata.style(),
                metadata.aspectRatio(),
                metadata.scriptType(),
                metadata.creationMode(),
                now));
        return toWorkDetail(work, List.of());
    }

    @Transactional(readOnly = true)
    public PageResult<StudioWorkView> listWorks(int page, int size, LocalPrincipal actor) {
        validatePage(page, size);
        Page<StudioWorkEntity> result = workRepository
                .findByOwnerUserIdAndDeletedAtIsNullOrderByUpdatedAtDescIdDesc(
                        actor.id(), PageRequest.of(page, size));
        return new PageResult<>(
                result.stream().map(StudioService::toWorkView).toList(),
                page,
                size,
                result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public StudioWorkDetailView getWork(long workId, LocalPrincipal actor) {
        StudioWorkEntity work = requireAccessibleWork(workId, actor);
        return toWorkDetail(work, episodeRepository.findByWorkIdOrderByEpisodeNoAscIdAsc(workId));
    }

    @Transactional
    public StudioWorkDetailView updateWork(
            long workId, StudioWorkMetadata metadata, String status, Long expectedVersion, LocalPrincipal actor) {
        StudioWorkStatus parsedStatus = status == null ? null : StudioWorkStatus.parse(status);
        StudioWorkEntity work = lockAccessibleWork(workId, actor);
        requireExpectedVersion(work, expectedVersion);
        work.updateMetadata(
                metadata.title().trim(),
                metadata.description(),
                metadata.genre(),
                metadata.style(),
                metadata.aspectRatio(),
                metadata.scriptType(),
                metadata.creationMode(),
                parsedStatus,
                clock.instant());
        return toWorkDetail(work, episodeRepository.findByWorkIdOrderByEpisodeNoAscIdAsc(workId));
    }

    @Transactional
    public void deleteWork(long workId, LocalPrincipal actor) {
        StudioWorkEntity work = lockWorkForMutation(workId);
        authorizeWork(work, actor);
        if (work.isDeleted()) {
            return;
        }
        work.markDeleted(clock.instant());
    }

    @Transactional
    public StudioEpisodeDetailView createEpisode(
            long workId, String title, Integer episodeNo, Long expectedWorkVersion, LocalPrincipal actor) {
        StudioWorkEntity work = lockAccessibleWork(workId, actor);
        requireExpectedVersion(work, expectedWorkVersion);
        int resolvedEpisodeNo;
        if (episodeNo == null) {
            resolvedEpisodeNo = Math.toIntExact(episodeRepository.findMaxEpisodeNo(workId) + 1);
        } else {
            if (episodeRepository.existsByWorkIdAndEpisodeNo(workId, episodeNo)) {
                throw new ConflictException(
                        "STUDIO_EPISODE_NO_CONFLICT",
                        "An episode with this number already exists in the work.");
            }
            resolvedEpisodeNo = episodeNo;
        }
        Instant now = clock.instant();
        StudioEpisodeEntity episode = episodeRepository.save(
                new StudioEpisodeEntity(
                        workId, work.getOwnerUserId(), resolvedEpisodeNo, title.trim(), now));
        work.touch(now);
        return toEpisodeDetail(episode, List.of());
    }

    @Transactional(readOnly = true)
    public PageResult<StudioEpisodeView> listEpisodes(
            long workId, int page, int size, LocalPrincipal actor) {
        validatePage(page, size);
        requireAccessibleWork(workId, actor);
        Page<StudioEpisodeEntity> result = episodeRepository.findByWorkIdOrderByEpisodeNoAscIdAsc(
                workId, PageRequest.of(page, size));
        return new PageResult<>(
                result.stream().map(StudioService::toEpisodeView).toList(),
                page,
                size,
                result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public StudioEpisodeDetailView getEpisode(long episodeId, LocalPrincipal actor) {
        StudioEpisodeEntity episode = requireAccessibleEpisode(episodeId, actor);
        return toEpisodeDetail(episode, loadStageSummaries(episodeId));
    }

    @Transactional(readOnly = true)
    public StudioEpisodeReference requireEpisodeForGeneration(long episodeId, LocalPrincipal actor) {
        StudioEpisodeEntity episode = requireAccessibleEpisode(episodeId, actor);
        return new StudioEpisodeReference(episode.getId(), episode.getWorkId(), episode.getOwnerUserId());
    }

    @Transactional(readOnly = true)
    public StudioStageView getStage(long episodeId, String stageValue, LocalPrincipal actor) {
        StudioStage stage = StudioStage.parse(stageValue);
        requireAccessibleEpisode(episodeId, actor);
        StudioStageDocumentEntity document = stageDocumentRepository
                .findByEpisodeIdAndStage(episodeId, stage.name())
                .orElseThrow(() -> new NotFoundException(
                        "STUDIO_STAGE_NOT_FOUND", "Stage document was not found."));
        return toStageView(document);
    }

    @Transactional
    public StudioStageView saveStage(
            long episodeId,
            String stageValue,
            String contentJson,
            Long expectedRevision,
            LocalPrincipal actor) {
        StudioStage stage = StudioStage.parse(stageValue);
        StudioEpisodeEntity episode = lockAccessibleEpisode(episodeId, actor);
        StudioWorkEntity work = lockWorkForMutation(episode.getWorkId());
        requireActiveWork(work);
        validateStageContent(contentJson);
        StudioStageDocumentEntity document = stageDocumentRepository
                .findByEpisodeIdAndStage(episodeId, stage.name())
                .orElse(null);
        Instant now = clock.instant();
        if (document == null) {
            if (expectedRevision != null && expectedRevision != 0L && expectedRevision != 1L) {
                throw stageRevisionConflict();
            }
            document = stageDocumentRepository.save(
                    new StudioStageDocumentEntity(episodeId, stage.name(), contentJson, now));
        } else {
            if (expectedRevision != null && expectedRevision.longValue() != document.getRevision()) {
                throw stageRevisionConflict();
            }
            document.updateContent(contentJson, now);
        }
        episode.touch(now);
        work.touch(now);
        return toStageView(document);
    }

    @Transactional
    public StudioStageView applyGenerationResult(
            long episodeId, String stageValue, String contentJson, LocalPrincipal actor) {
        StudioStage stage = StudioStage.parse(stageValue);
        StudioEpisodeEntity episode = lockAccessibleEpisode(episodeId, actor);
        StudioWorkEntity work = lockWorkForMutation(episode.getWorkId());
        requireActiveWork(work);
        validateStageContent(contentJson);
        StudioStageDocumentEntity document = stageDocumentRepository
                .findByEpisodeIdAndStage(episodeId, stage.name())
                .orElse(null);
        Instant now = clock.instant();
        if (document == null) {
            document = stageDocumentRepository.save(
                    new StudioStageDocumentEntity(episodeId, stage.name(), contentJson, now));
        } else {
            document.updateContent(contentJson, now);
        }
        episode.touch(now);
        work.touch(now);
        return toStageView(document);
    }

    @Transactional
    public StudioEpisodeDetailView advanceEpisode(
            long episodeId,
            String stageValue,
            String statusValue,
            Long expectedWorkVersion,
            LocalPrincipal actor) {
        StudioStage stage = StudioStage.parse(stageValue);
        StudioWorkStatus status = statusValue == null ? null : StudioWorkStatus.parse(statusValue);
        StudioEpisodeEntity episode = lockAccessibleEpisode(episodeId, actor);
        StudioWorkEntity work = lockWorkForMutation(episode.getWorkId());
        requireActiveWork(work);
        requireExpectedVersion(work, expectedWorkVersion);
        Instant now = clock.instant();
        episode.advance(stage, status, now);
        work.advance(stage, status, now);
        return toEpisodeDetail(episode, loadStageSummaries(episodeId));
    }

    private StudioWorkEntity requireAccessibleWork(long workId, LocalPrincipal actor) {
        StudioWorkEntity work = workRepository.findById(workId)
                .orElseThrow(() -> workNotFound());
        if (work.isDeleted()) {
            throw workNotFound();
        }
        authorizeWork(work, actor);
        return work;
    }

    private StudioWorkEntity lockAccessibleWork(long workId, LocalPrincipal actor) {
        StudioWorkEntity work = lockWorkForMutation(workId);
        requireActiveWork(work);
        authorizeWork(work, actor);
        return work;
    }

    private StudioWorkEntity lockWorkForMutation(long workId) {
        return workRepository.findByIdForUpdate(workId)
                .orElseThrow(() -> workNotFound());
    }

    private StudioEpisodeEntity requireAccessibleEpisode(long episodeId, LocalPrincipal actor) {
        StudioEpisodeEntity episode = episodeRepository.findById(episodeId)
                .orElseThrow(() -> episodeNotFound());
        authorizeEpisode(episode, actor);
        StudioWorkEntity work = workRepository.findById(episode.getWorkId())
                .orElseThrow(() -> workNotFound());
        requireActiveWork(work);
        return episode;
    }

    private StudioEpisodeEntity lockAccessibleEpisode(long episodeId, LocalPrincipal actor) {
        StudioEpisodeEntity episode = episodeRepository.findByIdForUpdate(episodeId)
                .orElseThrow(() -> episodeNotFound());
        authorizeEpisode(episode, actor);
        return episode;
    }

    private static void requireActiveWork(StudioWorkEntity work) {
        if (work.isDeleted()) {
            throw workNotFound();
        }
    }

    private static void requireExpectedVersion(StudioWorkEntity work, Long expectedVersion) {
        if (expectedVersion != null && expectedVersion.longValue() != work.getVersion()) {
            throw new ConflictException(
                    "STUDIO_WORK_VERSION_CONFLICT",
                    "Studio work version does not match expectedVersion.");
        }
    }

    private static void authorizeWork(StudioWorkEntity work, LocalPrincipal actor) {
        if (!actor.isMgt() && work.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException(
                    "STUDIO_WORK_ACCESS_DENIED", "You do not have access to this studio work.");
        }
    }

    private static void authorizeEpisode(StudioEpisodeEntity episode, LocalPrincipal actor) {
        if (!actor.isMgt() && episode.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException(
                    "STUDIO_EPISODE_ACCESS_DENIED", "You do not have access to this studio episode.");
        }
    }

    private static NotFoundException workNotFound() {
        return new NotFoundException("STUDIO_WORK_NOT_FOUND", "Studio work was not found.");
    }

    private static NotFoundException episodeNotFound() {
        return new NotFoundException("STUDIO_EPISODE_NOT_FOUND", "Studio episode was not found.");
    }

    private static ConflictException stageRevisionConflict() {
        return new ConflictException(
                "STUDIO_STAGE_REVISION_CONFLICT",
                "Stage document revision does not match expectedRevision.");
    }

    private void validateStageContent(String contentJson) {
        if (contentJson.length() > MAX_STAGE_CONTENT_LENGTH) {
            throw invalidStageContent();
        }
        try {
            JsonNode parsed = objectMapper.reader()
                    .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .readTree(contentJson);
            if (parsed.isMissingNode()) {
                throw invalidStageContent();
            }
        } catch (JacksonException exception) {
            throw invalidStageContent();
        }
    }

    private static ValidationException invalidStageContent() {
        return new ValidationException(
                "INVALID_STAGE_CONTENT",
                "contentJson must be a valid JSON value of at most 1048576 characters.");
    }

    private List<StudioStageSummaryView> loadStageSummaries(long episodeId) {
        return stageDocumentRepository.findByEpisodeId(episodeId).stream()
                .sorted(Comparator.comparingInt(
                        document -> StudioStage.valueOf(document.getStage()).ordinal()))
                .map(document -> new StudioStageSummaryView(
                        document.getStage(), document.getRevision(), document.getUpdatedAt()))
                .toList();
    }

    private static void validatePage(int page, int size) {
        PageValidator.validate(page, size);
    }

    private static StudioWorkView toWorkView(StudioWorkEntity work) {
        return new StudioWorkView(
                work.getId(),
                work.getTitle(),
                work.getDescription(),
                work.getGenre(),
                work.getStyle(),
                work.getAspectRatio(),
                work.getScriptType(),
                work.getCreationMode(),
                work.getStatus(),
                work.getCurrentStep(),
                work.getVersion(),
                work.getCreatedAt(),
                work.getUpdatedAt());
    }

    private static StudioWorkDetailView toWorkDetail(
            StudioWorkEntity work, List<StudioEpisodeEntity> episodes) {
        return new StudioWorkDetailView(
                work.getId(),
                work.getTitle(),
                work.getDescription(),
                work.getGenre(),
                work.getStyle(),
                work.getAspectRatio(),
                work.getScriptType(),
                work.getCreationMode(),
                work.getStatus(),
                work.getCurrentStep(),
                work.getVersion(),
                work.getCreatedAt(),
                work.getUpdatedAt(),
                episodes.stream().map(StudioService::toEpisodeView).toList());
    }

    private static StudioEpisodeView toEpisodeView(StudioEpisodeEntity episode) {
        return new StudioEpisodeView(
                episode.getId(),
                episode.getWorkId(),
                episode.getEpisodeNo(),
                episode.getTitle(),
                episode.getCurrentStep(),
                episode.getStatus(),
                episode.getVersion(),
                episode.getCreatedAt(),
                episode.getUpdatedAt());
    }

    private static StudioEpisodeDetailView toEpisodeDetail(
            StudioEpisodeEntity episode, List<StudioStageSummaryView> stages) {
        return new StudioEpisodeDetailView(
                episode.getId(),
                episode.getWorkId(),
                episode.getEpisodeNo(),
                episode.getTitle(),
                episode.getCurrentStep(),
                episode.getStatus(),
                episode.getVersion(),
                episode.getCreatedAt(),
                episode.getUpdatedAt(),
                stages);
    }

    private static StudioStageView toStageView(StudioStageDocumentEntity document) {
        return new StudioStageView(
                document.getStage(),
                document.getContentJson(),
                document.getRevision(),
                document.getUpdatedAt());
    }
}
