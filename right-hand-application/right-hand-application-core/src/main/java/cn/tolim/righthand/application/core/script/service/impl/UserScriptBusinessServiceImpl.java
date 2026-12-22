package cn.tolim.righthand.application.core.script.service.impl;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.common.page.SafePageUtils;
import cn.tolim.righthand.application.core.enums.ProjectTypeEnum;
import cn.tolim.righthand.application.core.enums.ScriptStatusEnum;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicScript;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicEpisodeService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicScriptService;
import cn.tolim.righthand.application.core.project.service.IProjectContentGuardService;
import cn.tolim.righthand.application.core.script.dto.UserScriptAutoSaveRequest;
import cn.tolim.righthand.application.core.script.dto.UserScriptQueryRequest;
import cn.tolim.righthand.application.core.script.dto.UserScriptSaveRequest;
import cn.tolim.righthand.application.core.script.dto.UserScriptUploadRequest;
import cn.tolim.righthand.application.core.script.helper.ScriptFileExtractor;
import cn.tolim.righthand.application.core.script.helper.UserScriptContentHash;
import cn.tolim.righthand.application.core.script.service.IUserScriptBusinessService;
import cn.tolim.righthand.application.core.script.service.ScriptLimitsService;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
public class UserScriptBusinessServiceImpl implements IUserScriptBusinessService {
    private static final Pattern HTML_TAG_PATTERN = Pattern.compile("</?[a-zA-Z][a-zA-Z0-9]*(\\s[^<>]*)?/?>");

    private static final Pattern BR_TAG_PATTERN = Pattern.compile("(?i)</?br\\s*/?>");

    private static final Set<String> ALLOWED_UPLOAD_EXTENSIONS = Set.of(ScriptFileExtractor.EXT_TXT);

    private static final long MAX_UPLOAD_FILE_BYTES = 10L * 1024L * 1024L;

    @Autowired
    private IRightHandComicScriptService rightHandComicScriptService;

    @Autowired
    private IRightHandComicProjectService rightHandComicProjectService;

    @Autowired
    private IRightHandComicEpisodeService rightHandComicEpisodeService;

    @Autowired
    private IProjectContentGuardService projectContentGuardService;

    @Autowired
    private ScriptLimitsService scriptLimitsService;

    private RightHandComicProject getAndCheckProject(Long projectId, Long userId) {
        return getAndCheckProject(projectId, userId, false);
    }

    private RightHandComicProject getAndCheckProject(Long projectId, Long userId, boolean forUpdate) {
        LambdaQueryWrapper<RightHandComicProject> wrapper = Wrappers.<RightHandComicProject>lambdaQuery()
                .eq(RightHandComicProject::getId, projectId)
                .eq(RightHandComicProject::getUserId, userId)
                .eq(RightHandComicProject::getDelFlag, "0");
        if (forUpdate) {
            wrapper.last("FOR UPDATE");
        }
        RightHandComicProject project =
                rightHandComicProjectService.list(wrapper).stream().findFirst().orElse(null);
        if (project == null) {
            log.info(Messages.get(
                    "log.application_core.script.service.impl.user_script_business_service_impl.1", projectId, userId));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
        }
        if (forUpdate) {
            projectContentGuardService.assertProjectEditable(project);
        }
        return project;
    }

    private void checkEpisodeBelongsToProject(Long episodeId, Long projectId) {
        if (episodeId == null || episodeId == 0L) {
            return;
        }
        RightHandComicEpisode episode =
                rightHandComicEpisodeService.getOne(Wrappers.<RightHandComicEpisode>lambdaQuery()
                        .eq(RightHandComicEpisode::getId, episodeId)
                        .eq(RightHandComicEpisode::getProjectId, projectId)
                        .eq(RightHandComicEpisode::getDelFlag, "0"));
        if (episode == null) {
            throw new RuntimeException(
                    Messages.get("error.application_core.generation.service.generation_resource_resolver.3"));
        }
    }

    private RightHandComicProject validateRequest(
            Long projectId, Long episodeId, String originalText, Long userId, boolean lockProject) {
        RightHandComicProject project = getAndCheckProject(projectId, userId, lockProject);
        boolean isMovie = ProjectTypeEnum.MOVIE.getValue().equals(project.getProjectType());
        if (isMovie && episodeId != 0L) {
            throw new RuntimeException(
                    Messages.get("error.application_core.script.service.impl.user_script_business_service_impl.1"));
        }
        if (!isMovie) {
            if (episodeId == 0L) {
                throw new RuntimeException(
                        Messages.get("error.application_core.script.service.impl.user_script_business_service_impl.2"));
            }
            checkEpisodeBelongsToProject(episodeId, projectId);
        }
        assertOnlyLineBreakHtml(originalText);
        ScriptLimitsService.Limits limits = scriptLimitsService.current();
        ScriptLimitsService.validate(
                originalText, isMovie ? limits.movieMaxChars() : limits.episodeMaxChars(), isMovie ? "电影剧本" : "单集剧本");
        return project;
    }

    private RightHandComicScript getCurrentScript(Long projectId, Long episodeId, Long userId, boolean forUpdate) {
        LambdaQueryWrapper<RightHandComicScript> wrapper = Wrappers.<RightHandComicScript>lambdaQuery()
                .select(
                        RightHandComicScript::getId,
                        RightHandComicScript::getProjectId,
                        RightHandComicScript::getEpisodeId,
                        RightHandComicScript::getOriginalText,
                        RightHandComicScript::getIsExtracted,
                        RightHandComicScript::getComicVersion,
                        RightHandComicScript::getStatus,
                        RightHandComicScript::getCreateTime,
                        RightHandComicScript::getUpdateTime)
                .eq(RightHandComicScript::getProjectId, projectId)
                .eq(RightHandComicScript::getEpisodeId, episodeId)
                .eq(RightHandComicScript::getUserId, userId)
                .eq(RightHandComicScript::getStatus, ScriptStatusEnum.IN_USE.getValue())
                .eq(RightHandComicScript::getDelFlag, "0")
                .orderByDesc(RightHandComicScript::getId);
        wrapper.last(forUpdate ? "LIMIT 1 FOR UPDATE" : "LIMIT 1");
        return rightHandComicScriptService.list(wrapper).stream().findFirst().orElse(null);
    }

    private RightHandComicScript getAndCheckScript(Long id, Long userId) {
        RightHandComicScript script = rightHandComicScriptService.getOne(Wrappers.<RightHandComicScript>lambdaQuery()
                .select(
                        RightHandComicScript::getId,
                        RightHandComicScript::getProjectId,
                        RightHandComicScript::getStatus)
                .eq(RightHandComicScript::getId, id)
                .eq(RightHandComicScript::getUserId, userId)
                .eq(RightHandComicScript::getDelFlag, "0"));
        if (script == null) {
            throw new RuntimeException(
                    Messages.get("error.application_core.script.service.impl.user_script_business_service_impl.3"));
        }
        getAndCheckProject(script.getProjectId(), userId);
        return script;
    }

    private void assertBaselineMatches(
            RightHandComicScript currentScript,
            Long baseScriptId,
            String baseContentHash,
            Long projectId,
            Long episodeId,
            Long userId) {
        boolean hasBaseScriptId = Objects.nonNull(baseScriptId);
        boolean hasBaseContentHash = StrUtil.isNotBlank(baseContentHash);
        if (!hasBaseScriptId && !hasBaseContentHash) {
            return;
        }
        if (!hasBaseScriptId || !hasBaseContentHash) {
            log.info(Messages.get(
                    "log.application_core.script.service.impl.user_script_business_service_impl.2",
                    projectId,
                    episodeId,
                    userId));
            throw new ServiceException(
                    Messages.get("error.application_core.script.service.impl.user_script_business_service_impl.4"),
                    400);
        }

        boolean matched;
        if (Objects.isNull(currentScript)) {
            matched = Objects.equals(0L, baseScriptId)
                    && UserScriptContentHash.calculate("").equalsIgnoreCase(baseContentHash);
        } else {
            matched = Objects.equals(currentScript.getId(), baseScriptId)
                    && UserScriptContentHash.calculate(currentScript.getOriginalText())
                            .equalsIgnoreCase(baseContentHash);
        }
        if (!matched) {
            log.info(Messages.get(
                    "log.application_core.script.service.impl.user_script_business_service_impl.3",
                    projectId,
                    episodeId,
                    userId,
                    baseScriptId,
                    Objects.isNull(currentScript) ? null : currentScript.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.script.service.impl.user_script_business_service_impl.5"),
                    409);
        }
    }

    @Override
    public List<RightHandComicScript> selectUserScriptList(UserScriptQueryRequest request, Long userId) {
        getAndCheckProject(request.getProjectId(), userId);

        LambdaQueryWrapper<RightHandComicScript> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandComicScript::getId,
                RightHandComicScript::getProjectId,
                RightHandComicScript::getEpisodeId,
                RightHandComicScript::getOriginalText,
                RightHandComicScript::getIsExtracted,
                RightHandComicScript::getComicVersion,
                RightHandComicScript::getStatus,
                RightHandComicScript::getCreateTime,
                RightHandComicScript::getUpdateTime);
        wrapper.eq(RightHandComicScript::getProjectId, request.getProjectId());
        wrapper.eq(RightHandComicScript::getUserId, userId);
        wrapper.eq(RightHandComicScript::getDelFlag, "0");
        if (request.getEpisodeId() != null) {
            wrapper.eq(RightHandComicScript::getEpisodeId, request.getEpisodeId());
        }
        if (request.getStatus() != null) {
            wrapper.eq(RightHandComicScript::getStatus, request.getStatus());
        }
        wrapper.orderByDesc(RightHandComicScript::getComicVersion);
        SafePageUtils.startClampedPage();
        return rightHandComicScriptService.list(wrapper);
    }

    @Override
    public RightHandComicScript selectUserScriptByProject(Long projectId, Long episodeId, Long userId) {
        getAndCheckProject(projectId, userId);

        if (episodeId != null && episodeId != 0L) {
            checkEpisodeBelongsToProject(episodeId, projectId);
        }

        RightHandComicScript script = rightHandComicScriptService.getOne(Wrappers.<RightHandComicScript>lambdaQuery()
                .select(
                        RightHandComicScript::getId,
                        RightHandComicScript::getProjectId,
                        RightHandComicScript::getEpisodeId,
                        RightHandComicScript::getOriginalText,
                        RightHandComicScript::getIsExtracted,
                        RightHandComicScript::getComicVersion,
                        RightHandComicScript::getStatus,
                        RightHandComicScript::getCreateTime,
                        RightHandComicScript::getUpdateTime)
                .eq(RightHandComicScript::getProjectId, projectId)
                .eq(RightHandComicScript::getEpisodeId, episodeId)
                .eq(RightHandComicScript::getUserId, userId)
                .eq(RightHandComicScript::getStatus, ScriptStatusEnum.IN_USE.getValue())
                .eq(RightHandComicScript::getDelFlag, "0"));

        if (script == null) {
            script = rightHandComicScriptService
                    .list(Wrappers.<RightHandComicScript>lambdaQuery()
                            .select(
                                    RightHandComicScript::getId,
                                    RightHandComicScript::getProjectId,
                                    RightHandComicScript::getEpisodeId,
                                    RightHandComicScript::getOriginalText,
                                    RightHandComicScript::getIsExtracted,
                                    RightHandComicScript::getComicVersion,
                                    RightHandComicScript::getStatus,
                                    RightHandComicScript::getCreateTime,
                                    RightHandComicScript::getUpdateTime)
                            .eq(RightHandComicScript::getProjectId, projectId)
                            .eq(RightHandComicScript::getEpisodeId, episodeId)
                            .eq(RightHandComicScript::getUserId, userId)
                            .eq(RightHandComicScript::getStatus, ScriptStatusEnum.DRAFT.getValue())
                            .eq(RightHandComicScript::getDelFlag, "0")
                            .orderByDesc(RightHandComicScript::getComicVersion)
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
        }

        return script;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RightHandComicScript saveUserScript(UserScriptSaveRequest request, Long userId) {
        validateRequest(request.getProjectId(), request.getEpisodeId(), request.getOriginalText(), userId, true);

        return doSaveAsNewVersion(
                request.getProjectId(),
                request.getEpisodeId(),
                userId,
                request.getOriginalText(),
                request.getBaseScriptId(),
                request.getBaseContentHash());
    }

    private RightHandComicScript doSaveAsNewVersion(
            Long projectId,
            Long episodeId,
            Long userId,
            String originalText,
            Long baseScriptId,
            String baseContentHash) {
        RightHandComicScript currentScript = getCurrentScript(projectId, episodeId, userId, true);
        assertBaselineMatches(currentScript, baseScriptId, baseContentHash, projectId, episodeId, userId);

        if (currentScript == null) {
            RightHandComicScript script = new RightHandComicScript();
            script.setProjectId(projectId);
            script.setEpisodeId(episodeId);
            script.setUserId(userId);
            script.setOriginalText(originalText);
            script.setComicVersion(1);
            script.setStatus(ScriptStatusEnum.IN_USE.getValue());
            script.setIsExtracted(0);
            script.setDelFlag("0");
            script.setCreateBy(String.valueOf(userId));
            script.setCreateTime(DateUtils.getNowDate());
            rightHandComicScriptService.save(script);
            return script;
        } else {
            LambdaUpdateWrapper<RightHandComicScript> updateWrapper = Wrappers.lambdaUpdate();
            updateWrapper.eq(RightHandComicScript::getId, currentScript.getId());
            updateWrapper.set(RightHandComicScript::getStatus, ScriptStatusEnum.HISTORY.getValue());
            updateWrapper.set(RightHandComicScript::getUpdateBy, String.valueOf(userId));
            updateWrapper.set(RightHandComicScript::getUpdateTime, DateUtils.getNowDate());
            rightHandComicScriptService.update(updateWrapper);

            RightHandComicScript newScript = new RightHandComicScript();
            newScript.setProjectId(currentScript.getProjectId());
            newScript.setEpisodeId(currentScript.getEpisodeId());
            newScript.setUserId(userId);
            newScript.setOriginalText(originalText);
            newScript.setComicVersion(currentScript.getComicVersion() + 1);
            newScript.setStatus(ScriptStatusEnum.IN_USE.getValue());
            newScript.setIsExtracted(currentScript.getIsExtracted());
            newScript.setDelFlag("0");
            newScript.setCreateBy(String.valueOf(userId));
            newScript.setCreateTime(DateUtils.getNowDate());
            rightHandComicScriptService.save(newScript);
            return newScript;
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RightHandComicScript autoSaveUserScript(UserScriptAutoSaveRequest request, Long userId) {
        validateRequest(request.getProjectId(), request.getEpisodeId(), request.getOriginalText(), userId, true);

        RightHandComicScript currentScript =
                getCurrentScript(request.getProjectId(), request.getEpisodeId(), userId, true);
        assertBaselineMatches(
                currentScript,
                request.getBaseScriptId(),
                request.getBaseContentHash(),
                request.getProjectId(),
                request.getEpisodeId(),
                userId);

        if (Objects.isNull(currentScript)) {
            RightHandComicScript script = new RightHandComicScript();
            script.setProjectId(request.getProjectId());
            script.setEpisodeId(request.getEpisodeId());
            script.setUserId(userId);
            script.setOriginalText(request.getOriginalText());
            script.setComicVersion(1);
            script.setStatus(ScriptStatusEnum.IN_USE.getValue());
            script.setIsExtracted(0);
            script.setDelFlag("0");
            script.setCreateBy(String.valueOf(userId));
            script.setCreateTime(DateUtils.getNowDate());
            rightHandComicScriptService.save(script);
            return script;
        }
        LambdaUpdateWrapper<RightHandComicScript> updateWrapper = Wrappers.lambdaUpdate();
        updateWrapper.eq(RightHandComicScript::getId, currentScript.getId());
        updateWrapper.set(RightHandComicScript::getOriginalText, request.getOriginalText());
        updateWrapper.set(RightHandComicScript::getUpdateBy, String.valueOf(userId));
        updateWrapper.set(RightHandComicScript::getUpdateTime, DateUtils.getNowDate());
        rightHandComicScriptService.update(updateWrapper);

        currentScript.setOriginalText(request.getOriginalText());
        currentScript.setUpdateTime(DateUtils.getNowDate());
        return currentScript;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RightHandComicScript uploadUserScript(UserScriptUploadRequest request, Long userId) {
        Long projectId = request.getProjectId();
        Long episodeId = request.getEpisodeId();
        MultipartFile file = request.getFile();

        RightHandComicProject project = getAndCheckProject(projectId, userId);

        if (Objects.isNull(file) || file.isEmpty()) {
            log.error(Messages.get(
                    "log.application_core.script.service.impl.user_script_business_service_impl.4", projectId, userId));
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.admin_upload_service_impl.1"));
        }

        String ext = FileUtil.extName(file.getOriginalFilename());
        ext = StrUtil.isBlank(ext) ? "" : ext.toLowerCase();
        if (!ALLOWED_UPLOAD_EXTENSIONS.contains(ext)) {
            log.error(Messages.get(
                    "log.application_core.script.service.impl.user_script_business_service_impl.5",
                    file.getOriginalFilename()));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.4"));
        }

        if (file.getSize() > MAX_UPLOAD_FILE_BYTES) {
            log.error(Messages.get(
                    "log.application_core.script.service.impl.user_script_business_service_impl.6",
                    file.getOriginalFilename(),
                    file.getSize(),
                    MAX_UPLOAD_FILE_BYTES));
            throw new ServiceException(
                    Messages.get("error.application_core.script.service.impl.user_script_business_service_impl.6"));
        }

        String originalText = ScriptFileExtractor.extractText(file, ext);
        if (StrUtil.isBlank(originalText)) {
            log.error(Messages.get(
                    "log.application_core.script.service.impl.user_script_business_service_impl.7",
                    file.getOriginalFilename()));
            throw new ServiceException(
                    Messages.get("error.application_core.script.service.impl.user_script_business_service_impl.7"));
        }

        assertOnlyLineBreakHtml(originalText);

        boolean isMovie = ProjectTypeEnum.MOVIE.getValue().equals(project.getProjectType());
        ScriptLimitsService.Limits limits = scriptLimitsService.current();

        if (isMovie) {
            ScriptLimitsService.validate(originalText, limits.movieMaxChars(), "电影剧本");
            getAndCheckProject(projectId, userId, true);
            return doSaveAsNewVersion(projectId, 0L, userId, originalText, null, null);
        }
        boolean singleEpisode = Objects.nonNull(episodeId) && episodeId != 0L;
        if (singleEpisode) {
            checkEpisodeBelongsToProject(episodeId, projectId);
            ScriptLimitsService.validate(originalText, limits.episodeMaxChars(), "单集剧本");
            getAndCheckProject(projectId, userId, true);
            return doSaveAsNewVersion(projectId, episodeId, userId, originalText, null, null);
        }

        ScriptLimitsService.validate(originalText, limits.seriesMaxChars(), "整篇剧本");
        log.info(Messages.get(
                "log.application_core.script.service.impl.user_script_business_service_impl.8", projectId, userId));
        throw new ServiceException(
                Messages.get("error.application_core.script.service.impl.user_script_business_service_impl.8"));
    }

    private void assertOnlyLineBreakHtml(String text) {
        if (StrUtil.isBlank(text)) {
            return;
        }
        String stripped = BR_TAG_PATTERN.matcher(text).replaceAll("");
        if (HTML_TAG_PATTERN.matcher(stripped).find()) {
            log.error(Messages.get(
                    "log.application_core.script.service.impl.user_script_business_service_impl.9", text.length()));
            throw new ServiceException(
                    Messages.get("error.application_core.script.service.impl.script_split_service_impl.11"));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int softDeleteUserScriptById(Long id, Long userId) {
        RightHandComicScript snapshot = getAndCheckScript(id, userId);
        getAndCheckProject(snapshot.getProjectId(), userId, true);

        RightHandComicScript script = rightHandComicScriptService
                .list(Wrappers.<RightHandComicScript>lambdaQuery()
                        .select(
                                RightHandComicScript::getId,
                                RightHandComicScript::getProjectId,
                                RightHandComicScript::getStatus)
                        .eq(RightHandComicScript::getId, id)
                        .eq(RightHandComicScript::getUserId, userId)
                        .eq(RightHandComicScript::getDelFlag, "0")
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(script)) {
            log.info(Messages.get(
                    "log.application_core.script.service.impl.user_script_business_service_impl.10", id, userId));
            throw new ServiceException(
                    Messages.get("error.application_core.script.service.impl.user_script_business_service_impl.3"));
        }
        if (!Objects.equals(ScriptStatusEnum.HISTORY.getValue(), script.getStatus())) {
            log.info(Messages.get(
                    "log.application_core.script.service.impl.user_script_business_service_impl.11",
                    id,
                    script.getStatus(),
                    userId));
            throw new ServiceException(
                    Messages.get("error.application_core.script.service.impl.user_script_business_service_impl.9"));
        }

        LambdaUpdateWrapper<RightHandComicScript> updateWrapper = Wrappers.lambdaUpdate();
        updateWrapper.eq(RightHandComicScript::getId, id);
        updateWrapper.eq(RightHandComicScript::getUserId, userId);
        updateWrapper.eq(RightHandComicScript::getStatus, ScriptStatusEnum.HISTORY.getValue());
        updateWrapper.eq(RightHandComicScript::getDelFlag, "0");
        updateWrapper.set(RightHandComicScript::getDelFlag, "1");
        updateWrapper.set(RightHandComicScript::getUpdateBy, String.valueOf(userId));
        updateWrapper.set(RightHandComicScript::getUpdateTime, DateUtils.getNowDate());
        return rightHandComicScriptService.update(updateWrapper) ? 1 : 0;
    }
}
