package cn.tolim.righthand.application.core.project.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandEpisodeEditor;
import cn.tolim.righthand.application.core.platform.domain.vo.RightHandPublicProjectVo;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicEpisodeService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandEpisodeEditorService;
import cn.tolim.righthand.application.core.project.dto.PublicVideoQueryRequest;
import cn.tolim.righthand.application.core.project.service.IPublicProjectBusinessService;
import cn.tolim.righthand.application.core.project.snapshot.model.ProjectCaseAccessSubject;
import cn.tolim.righthand.application.core.project.snapshot.service.IProjectCaseAccessService;
import cn.tolim.righthand.application.core.project.snapshot.vo.ProjectCaseAccessSummary;
import cn.tolim.righthand.application.core.project.util.PublicMediaMetadataResolver;
import cn.tolim.righthand.application.core.project.vo.PublicEpisodeVO;
import cn.tolim.righthand.application.core.project.vo.PublicProjectDetailVO;
import cn.tolim.righthand.application.core.project.vo.PublicVideoVO;
import cn.tolim.righthand.communal.core.domain.entity.SysUser;
import cn.tolim.righthand.core.service.ISysUserService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class PublicProjectBusinessServiceImpl implements IPublicProjectBusinessService {
    private static final String IS_PUBLIC_YES = "1";

    private static final Integer PROJECT_STATUS_AUDITING = 3;

    private static final Integer PROJECT_STATUS_APPROVED = 4;

    private static final Integer EPISODE_STATUS_AUDITING = 3;

    private static final Integer EPISODE_STATUS_APPROVED = 4;

    private static final String DEL_FLAG_NORMAL = "0";

    private static final String PROJECT_TYPE_MOVIE = "movie";

    private static final String PROJECT_TYPE_SERIES = "series";

    private static final Long MOVIE_EPISODE_ID = 0L;

    @Autowired
    private IRightHandComicProjectService rightHandComicProjectService;

    @Autowired
    private IRightHandComicEpisodeService rightHandComicEpisodeService;

    @Autowired
    private IRightHandEpisodeEditorService rightHandEpisodeEditorService;

    @Autowired
    private ISysUserService sysUserService;

    @Autowired
    private IProjectCaseAccessService projectCaseAccessService;

    @Override
    public AjaxResult listPublicVideo(PublicVideoQueryRequest request) {
        PageHelper.startPage(request.resolvePageNum(), request.resolvePageSize());
        List<RightHandPublicProjectVo> projectList = rightHandComicProjectService.selectPublicProjectVoList(
                request.getProjectName(), request.getProjectType());
        long total = new PageInfo<>(projectList).getTotal();

        if (CollectionUtil.isEmpty(projectList)) {
            return buildPageResult(total, new ArrayList<>());
        }

        List<RightHandPublicProjectVo> movieProjects = projectList.stream()
                .filter(project -> Objects.equals(project.getProjectType(), PROJECT_TYPE_MOVIE))
                .collect(Collectors.toList());
        Map<Long, String> movieVideoMap = queryMovieVideoMap(movieProjects);

        List<Long> seriesIds = filterProjectIdsByType(projectList, PROJECT_TYPE_SERIES);
        Map<Long, List<PublicEpisodeVO>> seriesEpisodeMap = queryPublicEpisodesByProjects(seriesIds);

        Map<Long, ProjectCaseAccessSummary> accessSummaryMap = projectCaseAccessService.evaluateBatch(
                projectList.stream().map(this::toAccessSubject).toList());

        List<PublicVideoVO> voList = projectList.stream()
                .map(project -> buildPublicVideoVo(
                        project, movieVideoMap, seriesEpisodeMap, accessSummaryMap.get(project.getId())))
                .collect(Collectors.toList());
        return buildPageResult(total, voList);
    }

    @Override
    public PublicProjectDetailVO getPublicProjectDetail(Long projectId) {
        RightHandComicProject project = getAndValidatePublicProject(projectId);

        SysUser author = sysUserService.selectUserById(project.getUserId());
        String authorNickname = Objects.isNull(author) ? null : author.getNickName();
        ProjectCaseAccessSummary accessSummary = projectCaseAccessService.evaluate(toAccessSubject(project));

        PublicMediaMetadataResolver.Metadata mediaMetadata =
                PublicMediaMetadataResolver.resolve(project.getAspectRatio());
        PublicProjectDetailVO.PublicProjectDetailVOBuilder builder = PublicProjectDetailVO.builder()
                .id(project.getId())
                .projectName(project.getProjectName())
                .authorNickname(authorNickname)
                .projectType(project.getProjectType())
                .coverUrl(project.getCoverUrl())
                .publishTime(project.getPublishTime())
                .updateTime(project.getUpdateTime())
                .projectDesc(project.getProjectDesc())
                .videoStyleType(project.getVideoStyleType())
                .mediaWidth(mediaMetadata.mediaWidth())
                .mediaHeight(mediaMetadata.mediaHeight())
                .aspectRatio(mediaMetadata.aspectRatio())
                .ratioSource(mediaMetadata.ratioSource())
                .allowPreview(Objects.equals(IS_PUBLIC_YES, project.getAllowPreview()))
                .allowCopy(Objects.equals(PROJECT_TYPE_MOVIE, project.getProjectType())
                        && Objects.equals(IS_PUBLIC_YES, project.getAllowCopy()))
                .canViewProjectContent(accessSummary.getCanViewProjectContent())
                .viewProjectContentReasonCode(accessSummary.getViewProjectContentReasonCode())
                .canCopyProject(accessSummary.getCanCopyProject())
                .copyProjectReasonCode(accessSummary.getCopyProjectReasonCode())
                .copyRequiresLogin(accessSummary.getCopyRequiresLogin())
                .copyLabel(project.getCopyLabel());

        if (Objects.equals(project.getProjectType(), PROJECT_TYPE_SERIES)) {
            List<PublicEpisodeVO> episodes =
                    queryPublicEpisodesByProjects(List.of(projectId)).getOrDefault(projectId, new ArrayList<>());
            builder.episodes(episodes);
            builder.episodeCount(episodes.size());
            String videoUrl = episodes.isEmpty() ? null : episodes.get(0).getVideoUrl();
            builder.finalVideoUrl(videoUrl);
            builder.previewVideoUrl(videoUrl);
        } else {
            String videoUrl = getFinalVideoUrl(
                    projectId, MOVIE_EPISODE_ID, project.getStatus(), Objects.nonNull(project.getPublishTime()));
            builder.finalVideoUrl(videoUrl);
            builder.previewVideoUrl(videoUrl);
        }
        return builder.build();
    }

    private AjaxResult buildPageResult(long total, List<PublicVideoVO> voList) {
        AjaxResult result = AjaxResult.success();
        result.put("total", total);
        result.put("data", voList);
        return result;
    }

    private List<Long> filterProjectIdsByType(List<RightHandPublicProjectVo> projectList, String projectType) {
        return projectList.stream()
                .filter(project -> Objects.equals(project.getProjectType(), projectType))
                .map(RightHandPublicProjectVo::getId)
                .collect(Collectors.toList());
    }

    private PublicVideoVO buildPublicVideoVo(
            RightHandPublicProjectVo project,
            Map<Long, String> movieVideoMap,
            Map<Long, List<PublicEpisodeVO>> seriesEpisodeMap,
            ProjectCaseAccessSummary accessSummary) {
        PublicMediaMetadataResolver.Metadata mediaMetadata =
                PublicMediaMetadataResolver.resolve(project.getAspectRatio());
        ProjectCaseAccessSummary effectiveAccess = Objects.requireNonNull(accessSummary);
        PublicVideoVO.PublicVideoVOBuilder builder = PublicVideoVO.builder()
                .id(project.getId())
                .projectName(project.getProjectName())
                .authorNickname(project.getAuthorNickname())
                .projectType(project.getProjectType())
                .projectDesc(project.getProjectDesc())
                .publishTime(project.getPublishTime())
                .coverUrl(project.getCoverUrl())
                .mediaWidth(mediaMetadata.mediaWidth())
                .mediaHeight(mediaMetadata.mediaHeight())
                .aspectRatio(mediaMetadata.aspectRatio())
                .ratioSource(mediaMetadata.ratioSource())
                .allowPreview(Objects.equals(IS_PUBLIC_YES, project.getAllowPreview()))
                .allowCopy(Objects.equals(PROJECT_TYPE_MOVIE, project.getProjectType())
                        && Objects.equals(IS_PUBLIC_YES, project.getAllowCopy()))
                .canViewProjectContent(effectiveAccess.getCanViewProjectContent())
                .viewProjectContentReasonCode(effectiveAccess.getViewProjectContentReasonCode())
                .canCopyProject(effectiveAccess.getCanCopyProject())
                .copyProjectReasonCode(effectiveAccess.getCopyProjectReasonCode())
                .copyRequiresLogin(effectiveAccess.getCopyRequiresLogin())
                .copyLabel(project.getCopyLabel());
        if (Objects.equals(project.getProjectType(), PROJECT_TYPE_SERIES)) {
            List<PublicEpisodeVO> episodes = seriesEpisodeMap.getOrDefault(project.getId(), new ArrayList<>());
            builder.episodeCount(episodes.size());
            String videoUrl = episodes.isEmpty() ? null : episodes.get(0).getVideoUrl();
            builder.finalVideoUrl(videoUrl);
            builder.previewVideoUrl(videoUrl);
        } else {
            String videoUrl = movieVideoMap.get(project.getId());
            builder.finalVideoUrl(videoUrl);
            builder.previewVideoUrl(videoUrl);
        }
        return builder.build();
    }

    private ProjectCaseAccessSubject toAccessSubject(RightHandPublicProjectVo project) {
        return ProjectCaseAccessSubject.builder()
                .projectId(project.getId())
                .projectType(project.getProjectType())
                .isPublic(IS_PUBLIC_YES)
                .delFlag(DEL_FLAG_NORMAL)
                .status(project.getStatus())
                .allowPreview(project.getAllowPreview())
                .allowCopy(project.getAllowCopy())
                .publishedSnapshotId(project.getPublishedSnapshotId())
                .build();
    }

    private ProjectCaseAccessSubject toAccessSubject(RightHandComicProject project) {
        return ProjectCaseAccessSubject.builder()
                .projectId(project.getId())
                .projectType(project.getProjectType())
                .isPublic(project.getIsPublic())
                .delFlag(project.getDelFlag())
                .status(project.getStatus())
                .allowPreview(project.getAllowPreview())
                .allowCopy(project.getAllowCopy())
                .publishedSnapshotId(project.getPublishedSnapshotId())
                .build();
    }

    private Map<Long, String> queryMovieVideoMap(List<RightHandPublicProjectVo> movieProjects) {
        Map<Long, String> videoMap = new HashMap<>();
        if (CollectionUtil.isEmpty(movieProjects)) {
            return videoMap;
        }
        Map<Long, Integer> statusById = new HashMap<>();
        Map<Long, Boolean> publishedRevisionById = new HashMap<>();
        for (RightHandPublicProjectVo project : movieProjects) {
            statusById.put(
                    project.getId(),
                    Objects.isNull(project.getStatus()) ? PROJECT_STATUS_AUDITING : project.getStatus());
            publishedRevisionById.put(project.getId(), Objects.nonNull(project.getPublishTime()));
        }
        LambdaQueryWrapper<RightHandEpisodeEditor> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandEpisodeEditor::getProjectId,
                RightHandEpisodeEditor::getFinalVideoUrl,
                RightHandEpisodeEditor::getPendingVideoUrl);
        wrapper.in(RightHandEpisodeEditor::getProjectId, statusById.keySet());
        wrapper.eq(RightHandEpisodeEditor::getEpisodeId, MOVIE_EPISODE_ID);
        wrapper.eq(RightHandEpisodeEditor::getDelFlag, DEL_FLAG_NORMAL);
        List<RightHandEpisodeEditor> editorList = rightHandEpisodeEditorService.list(wrapper);
        for (RightHandEpisodeEditor editor : editorList) {
            if (StrUtil.isBlank(editor.getFinalVideoUrl()) || videoMap.containsKey(editor.getProjectId())) {
                continue;
            }
            if (Objects.equals(statusById.get(editor.getProjectId()), PROJECT_STATUS_AUDITING)
                    && !Boolean.TRUE.equals(publishedRevisionById.get(editor.getProjectId()))) {
                continue;
            }
            videoMap.put(editor.getProjectId(), editor.getFinalVideoUrl());
        }
        return videoMap;
    }

    private Map<Long, List<PublicEpisodeVO>> queryPublicEpisodesByProjects(List<Long> seriesIds) {
        Map<Long, List<PublicEpisodeVO>> resultMap = new LinkedHashMap<>();
        if (CollectionUtil.isEmpty(seriesIds)) {
            return resultMap;
        }
        LambdaQueryWrapper<RightHandComicEpisode> episodeWrapper = Wrappers.lambdaQuery();
        episodeWrapper.select(
                RightHandComicEpisode::getId,
                RightHandComicEpisode::getProjectId,
                RightHandComicEpisode::getStatus,
                RightHandComicEpisode::getEpisodeNo,
                RightHandComicEpisode::getComicTitle,
                RightHandComicEpisode::getComicCoverUrl,
                RightHandComicEpisode::getPendingComicTitle,
                RightHandComicEpisode::getPendingComicDesc,
                RightHandComicEpisode::getPendingComicCoverUrl);
        episodeWrapper.in(RightHandComicEpisode::getProjectId, seriesIds);
        episodeWrapper.in(RightHandComicEpisode::getStatus, EPISODE_STATUS_AUDITING, EPISODE_STATUS_APPROVED);
        episodeWrapper.eq(RightHandComicEpisode::getDelFlag, DEL_FLAG_NORMAL);
        episodeWrapper.orderByAsc(RightHandComicEpisode::getEpisodeNo);
        List<RightHandComicEpisode> episodes = rightHandComicEpisodeService.list(episodeWrapper);
        if (CollectionUtil.isEmpty(episodes)) {
            return resultMap;
        }

        List<Long> episodeIds =
                episodes.stream().map(RightHandComicEpisode::getId).collect(Collectors.toList());
        Map<Long, RightHandEpisodeEditor> editorMap = queryEpisodeEditorMap(episodeIds);

        for (RightHandComicEpisode episode : episodes) {
            RightHandEpisodeEditor editor = editorMap.get(episode.getId());
            String videoUrl = Objects.isNull(editor) ? null : editor.getFinalVideoUrl();
            if (StrUtil.isBlank(videoUrl)) {
                continue;
            }
            if (Objects.equals(episode.getStatus(), EPISODE_STATUS_AUDITING)
                    && StrUtil.isBlank(editor.getPendingVideoUrl())
                    && !hasPendingEpisodeMetadata(episode)) {
                continue;
            }
            resultMap
                    .computeIfAbsent(episode.getProjectId(), key -> new ArrayList<>())
                    .add(PublicEpisodeVO.builder()
                            .episodeId(episode.getId())
                            .episodeNo(episode.getEpisodeNo())
                            .title(episode.getComicTitle())
                            .coverUrl(episode.getComicCoverUrl())
                            .videoUrl(videoUrl)
                            .build());
        }
        return resultMap;
    }

    private Map<Long, RightHandEpisodeEditor> queryEpisodeEditorMap(List<Long> episodeIds) {
        if (CollectionUtil.isEmpty(episodeIds)) {
            return new HashMap<>();
        }
        LambdaQueryWrapper<RightHandEpisodeEditor> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandEpisodeEditor::getEpisodeId,
                RightHandEpisodeEditor::getFinalVideoUrl,
                RightHandEpisodeEditor::getPendingVideoUrl);
        wrapper.in(RightHandEpisodeEditor::getEpisodeId, episodeIds);
        wrapper.eq(RightHandEpisodeEditor::getDelFlag, DEL_FLAG_NORMAL);
        List<RightHandEpisodeEditor> editorList = rightHandEpisodeEditorService.list(wrapper);
        return editorList.stream()
                .filter(editor -> StrUtil.isNotBlank(editor.getFinalVideoUrl()))
                .collect(Collectors.toMap(
                        RightHandEpisodeEditor::getEpisodeId, editor -> editor, (existing, replacement) -> existing));
    }

    private RightHandComicProject getAndValidatePublicProject(Long projectId) {
        LambdaQueryWrapper<RightHandComicProject> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandComicProject::getId, projectId);
        wrapper.eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL);
        RightHandComicProject project = rightHandComicProjectService.getOne(wrapper);

        if (Objects.isNull(project)) {
            log.info(Messages.get(
                    "log.application_core.project.service.impl.public_project_business_service_impl.1", projectId));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
        }
        if (!Objects.equals(project.getIsPublic(), IS_PUBLIC_YES)) {
            log.info(Messages.get(
                    "log.application_core.project.service.impl.public_project_business_service_impl.2", projectId));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
        }
        if (!Objects.equals(project.getStatus(), PROJECT_STATUS_APPROVED)
                && !Objects.equals(project.getStatus(), PROJECT_STATUS_AUDITING)) {
            log.info(Messages.get(
                    "log.application_core.project.service.impl.public_project_business_service_impl.3",
                    projectId,
                    project.getStatus()));
            throw new ServiceException(
                    Messages.get("error.application_core.project.service.impl.public_project_business_service_impl.1"));
        }
        return project;
    }

    private String getFinalVideoUrl(
            Long projectId, Long episodeId, Integer projectStatus, boolean hasPublishedRevision) {
        LambdaQueryWrapper<RightHandEpisodeEditor> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandEpisodeEditor::getId,
                RightHandEpisodeEditor::getFinalVideoUrl,
                RightHandEpisodeEditor::getPendingVideoUrl);
        wrapper.eq(RightHandEpisodeEditor::getProjectId, projectId);
        wrapper.eq(RightHandEpisodeEditor::getEpisodeId, episodeId);
        wrapper.eq(RightHandEpisodeEditor::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.orderByDesc(RightHandEpisodeEditor::getId);
        wrapper.last("LIMIT 1");
        RightHandEpisodeEditor editor =
                rightHandEpisodeEditorService.list(wrapper).stream().findFirst().orElse(null);
        if (Objects.isNull(editor)) {
            return null;
        }
        if (Objects.equals(projectStatus, PROJECT_STATUS_AUDITING) && !hasPublishedRevision) {
            return null;
        }
        return editor.getFinalVideoUrl();
    }

    private boolean hasPendingEpisodeMetadata(RightHandComicEpisode episode) {
        return StrUtil.isNotBlank(episode.getPendingComicTitle())
                || StrUtil.isNotBlank(episode.getPendingComicDesc())
                || StrUtil.isNotBlank(episode.getPendingComicCoverUrl());
    }
}
