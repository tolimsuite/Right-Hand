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
        RightHandComicProject project = rightHandComicProjectService.getOne(wrapper);
        if (project == null) {
            log.info("剧本操作项目缺失或越权, projectId={}, userId={}", projectId, userId);
            throw new ServiceException("项目不存在");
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
            throw new RuntimeException("剧集不存在或不属于该项目");
        }
    }

    private RightHandComicProject validateRequest(
            Long projectId, Long episodeId, String originalText, Long userId, boolean lockProject) {
        RightHandComicProject project = getAndCheckProject(projectId, userId, lockProject);
        boolean isMovie = ProjectTypeEnum.MOVIE.getValue().equals(project.getProjectType());
        if (isMovie && episodeId != 0L) {
            throw new RuntimeException("电影类型项目集数ID应为0");
        }
        if (!isMovie) {
            if (episodeId == 0L) {
                throw new RuntimeException("剧集类型项目必须指定集数ID");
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
        return rightHandComicScriptService.getOne(wrapper);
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
            throw new RuntimeException("剧本不存在");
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
            log.info("剧本保存基线参数不完整, projectId={}, episodeId={}, userId={}", projectId, episodeId, userId);
            throw new ServiceException("基线参数有误", 400);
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
            log.info(
                    "剧本保存基线冲突, projectId={}, episodeId={}, userId={}, baseScriptId={}, currentScriptId={}",
                    projectId,
                    episodeId,
                    userId,
                    baseScriptId,
                    Objects.isNull(currentScript) ? null : currentScript.getId());
            throw new ServiceException("剧本内容冲突", 409);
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
            script = rightHandComicScriptService.getOne(Wrappers.<RightHandComicScript>lambdaQuery()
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
                    .last("LIMIT 1"));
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
            log.error("剧本上传失败：文件为空, projectId={}, userId={}", projectId, userId);
            throw new ServiceException("请选择文件");
        }

        String ext = FileUtil.extName(file.getOriginalFilename());
        ext = StrUtil.isBlank(ext) ? "" : ext.toLowerCase();
        if (!ALLOWED_UPLOAD_EXTENSIONS.contains(ext)) {
            log.error("剧本上传失败：不支持的文件类型, fileName={}", file.getOriginalFilename());
            throw new ServiceException("格式不支持");
        }

        if (file.getSize() > MAX_UPLOAD_FILE_BYTES) {
            log.error(
                    "剧本上传失败：文件过大, fileName={}, size={}B, max={}B",
                    file.getOriginalFilename(),
                    file.getSize(),
                    MAX_UPLOAD_FILE_BYTES);
            throw new ServiceException("文件过大");
        }

        String originalText = ScriptFileExtractor.extractText(file, ext);
        if (StrUtil.isBlank(originalText)) {
            log.error("剧本上传失败：解析后内容为空, fileName={}", file.getOriginalFilename());
            throw new ServiceException("内容不能为空");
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
        log.info("剧本上传：剧集整篇请走分集导入接口, projectId={}, userId={}", projectId, userId);
        throw new ServiceException("请用分集导入");
    }

    private void assertOnlyLineBreakHtml(String text) {
        if (StrUtil.isBlank(text)) {
            return;
        }
        String stripped = BR_TAG_PATTERN.matcher(text).replaceAll("");
        if (HTML_TAG_PATTERN.matcher(stripped).find()) {
            log.error("剧本上传失败：含非法 HTML 标签, contentLen={}", text.length());
            throw new ServiceException("标签格式有误");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int softDeleteUserScriptById(Long id, Long userId) {
        RightHandComicScript snapshot = getAndCheckScript(id, userId);
        getAndCheckProject(snapshot.getProjectId(), userId, true);

        RightHandComicScript script = rightHandComicScriptService.getOne(Wrappers.<RightHandComicScript>lambdaQuery()
                .select(
                        RightHandComicScript::getId,
                        RightHandComicScript::getProjectId,
                        RightHandComicScript::getStatus)
                .eq(RightHandComicScript::getId, id)
                .eq(RightHandComicScript::getUserId, userId)
                .eq(RightHandComicScript::getDelFlag, "0")
                .last("FOR UPDATE"));
        if (Objects.isNull(script)) {
            log.info("剧本删除目标不存在, scriptId={}, userId={}", id, userId);
            throw new ServiceException("剧本不存在");
        }
        if (!Objects.equals(ScriptStatusEnum.HISTORY.getValue(), script.getStatus())) {
            log.info("剧本删除目标不是历史版本, scriptId={}, status={}, userId={}", id, script.getStatus(), userId);
            throw new ServiceException("仅历史可删除");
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
