package cn.tolim.righthand.application.core.compose.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.compose.dto.EpisodeFinalVideoDownloadRequest;
import cn.tolim.righthand.application.core.compose.service.EpisodeFinalVideoDownloadService;
import cn.tolim.righthand.application.core.compose.util.AttachmentDownloadNames;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandEpisodeEditor;
import cn.tolim.righthand.application.core.platform.mapper.RightHandEpisodeEditorMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicEpisodeService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class EpisodeFinalVideoDownloadServiceImpl implements EpisodeFinalVideoDownloadService {

    private static final String DEL_FLAG_NORMAL = "0";

    private static final int COPY_BUFFER_SIZE = 8192;

    private static final int CONNECT_TIMEOUT_MS = 10_000;

    private static final int READ_TIMEOUT_MS = 300_000;

    private static final int NAME_MAX_LEN = 40;

    private static final Long MOVIE_EPISODE_ID = 0L;

    private static final String MOVIE_EPISODE_LABEL = "完结";

    private final RightHandEpisodeEditorMapper rightHandEpisodeEditorMapper;

    private final IRightHandComicProjectService rightHandComicProjectService;

    private final IRightHandComicEpisodeService rightHandComicEpisodeService;

    private final MediaUrlResolver mediaUrlResolver;

    @Override
    public void streamFinalVideo(EpisodeFinalVideoDownloadRequest request, HttpServletResponse response) {
        if (Objects.isNull(request)
                || (Objects.isNull(request.getEpisodeEditorId())
                        && (Objects.isNull(request.getProjectId()) || Objects.isNull(request.getEpisodeId())))) {
            log.error("成片下载入参非法: episodeEditorId 与 projectId+episodeId 均为空");
            throw new ServiceException("参数有误");
        }
        Long userId = SecurityUtils.getUserId();
        RightHandEpisodeEditor editor = locateEditor(request, userId);
        String videoUrl = StrUtil.isNotBlank(editor.getPendingVideoUrl())
                ? editor.getPendingVideoUrl()
                : editor.getFinalVideoUrl();
        if (StrUtil.isBlank(videoUrl)) {
            log.info("成片下载无可用成片, episodeEditorId={}, exportStatus={}", editor.getId(), editor.getExportStatus());
            throw new ServiceException("暂无成片");
        }
        String fullUrl = mediaUrlResolver.toFullUrl(videoUrl);
        String timestamp = DateUtils.dateTimeNow();
        String ext = resolveExt(videoUrl);
        String projectName = loadProjectName(editor.getProjectId());
        RightHandComicEpisode episode = Objects.equals(editor.getEpisodeId(), MOVIE_EPISODE_ID)
                ? null
                : loadEpisode(editor.getProjectId(), editor.getEpisodeId());
        String asciiName = buildAsciiDownloadName(
                editor.getProjectId(), editor.getEpisodeId(), projectName, episode, timestamp, ext);
        String displayName = buildDisplayDownloadName(
                editor.getProjectId(), editor.getEpisodeId(), projectName, episode, timestamp, ext);

        HttpURLConnection connection = null;
        try {
            connection = openConnection(fullUrl);
            response.setContentType("video/mp4");
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            long contentLength = connection.getContentLengthLong();
            if (contentLength > 0) {
                response.setContentLengthLong(contentLength);
            }
            AttachmentDownloadNames.writeAttachmentHeader(response, asciiName, displayName);
            try (InputStream in = connection.getInputStream();
                    OutputStream out = response.getOutputStream()) {
                copyStream(in, out);
                out.flush();
            }
            log.info("成片流式下载完成, episodeEditorId={}, bytes={}", editor.getId(), contentLength);
        } catch (IOException ex) {
            log.warn("成片流式下载中断, episodeEditorId={}, err={}", editor.getId(), ex.getMessage());
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("成片下载源不可用, episodeEditorId={}, url={}", editor.getId(), fullUrl, ex);
            throw new ServiceException("成片源异常");
        } finally {
            if (Objects.nonNull(connection)) {
                connection.disconnect();
            }
        }
    }

    private RightHandEpisodeEditor locateEditor(EpisodeFinalVideoDownloadRequest request, Long userId) {
        if (Objects.nonNull(request.getEpisodeEditorId())) {
            RightHandEpisodeEditor editor =
                    rightHandEpisodeEditorMapper.selectOne(Wrappers.<RightHandEpisodeEditor>lambdaQuery()
                            .select(
                                    RightHandEpisodeEditor::getId, RightHandEpisodeEditor::getUserId,
                                    RightHandEpisodeEditor::getProjectId, RightHandEpisodeEditor::getEpisodeId,
                                    RightHandEpisodeEditor::getExportStatus, RightHandEpisodeEditor::getFinalVideoUrl,
                                    RightHandEpisodeEditor::getPendingVideoUrl, RightHandEpisodeEditor::getDelFlag)
                            .eq(RightHandEpisodeEditor::getId, request.getEpisodeEditorId())
                            .eq(RightHandEpisodeEditor::getDelFlag, DEL_FLAG_NORMAL)
                            .last("LIMIT 1"));
            if (Objects.isNull(editor)) {
                log.error("成片下载剪辑记录缺失, episodeEditorId={}", request.getEpisodeEditorId());
                throw new ServiceException("记录不存在");
            }
            if (!Objects.equals(editor.getUserId(), userId)) {
                log.error(
                        "成片下载越权, episodeEditorId={}, ownerId={}, userId={}",
                        editor.getId(),
                        editor.getUserId(),
                        userId);
                throw new ServiceException("无权操作");
            }
            return editor;
        }
        RightHandComicProject project = rightHandComicProjectService.getById(request.getProjectId());
        if (Objects.isNull(project) || !Objects.equals(project.getUserId(), userId)) {
            log.error("成片下载项目缺失或越权, projectId={}, userId={}", request.getProjectId(), userId);
            throw new ServiceException("项目不存在");
        }
        RightHandEpisodeEditor editor =
                rightHandEpisodeEditorMapper.selectOne(Wrappers.<RightHandEpisodeEditor>lambdaQuery()
                        .select(
                                RightHandEpisodeEditor::getId, RightHandEpisodeEditor::getUserId,
                                RightHandEpisodeEditor::getProjectId, RightHandEpisodeEditor::getEpisodeId,
                                RightHandEpisodeEditor::getExportStatus, RightHandEpisodeEditor::getFinalVideoUrl,
                                RightHandEpisodeEditor::getPendingVideoUrl, RightHandEpisodeEditor::getDelFlag)
                        .eq(RightHandEpisodeEditor::getUserId, userId)
                        .eq(RightHandEpisodeEditor::getProjectId, request.getProjectId())
                        .eq(RightHandEpisodeEditor::getEpisodeId, request.getEpisodeId())
                        .eq(RightHandEpisodeEditor::getDelFlag, DEL_FLAG_NORMAL)
                        .orderByDesc(RightHandEpisodeEditor::getId)
                        .last("LIMIT 1"));
        if (Objects.isNull(editor)) {
            log.info(
                    "成片下载未命中剪辑记录, projectId={}, episodeId={}, userId={}",
                    request.getProjectId(),
                    request.getEpisodeId(),
                    userId);
            throw new ServiceException("暂无成片");
        }
        return editor;
    }

    private String buildAsciiDownloadName(
            Long projectId,
            Long episodeId,
            String projectName,
            RightHandComicEpisode episode,
            String timestamp,
            String ext) {
        String projectToken = AttachmentDownloadNames.asciiToken(projectName, "project" + projectId);
        String episodeToken;
        if (Objects.equals(episodeId, MOVIE_EPISODE_ID)) {
            episodeToken = "final";
        } else {
            String titleToken =
                    Objects.isNull(episode) ? "" : AttachmentDownloadNames.asciiToken(episode.getComicTitle(), "");
            if (StrUtil.isNotBlank(titleToken)) {
                episodeToken = truncateName(titleToken);
            } else if (Objects.nonNull(episode) && Objects.nonNull(episode.getEpisodeNo())) {
                episodeToken = "ep" + episode.getEpisodeNo();
            } else {
                episodeToken = "ep" + episodeId;
            }
        }
        return truncateName(projectToken) + "_" + episodeToken + "_video_" + timestamp + ext;
    }

    private String buildDisplayDownloadName(
            Long projectId,
            Long episodeId,
            String projectName,
            RightHandComicEpisode episode,
            String timestamp,
            String ext) {
        String displayProject = truncateName(sanitizeFileName(projectName));
        if (StrUtil.isBlank(displayProject)) {
            displayProject = "项目" + projectId;
        }
        String episodeLabel = resolveEpisodeLabel(episodeId, episode);
        return displayProject + "_" + episodeLabel + "_成片_" + timestamp + ext;
    }

    private String loadProjectName(Long projectId) {
        RightHandComicProject project =
                rightHandComicProjectService.getOne(Wrappers.<RightHandComicProject>lambdaQuery()
                        .select(RightHandComicProject::getId, RightHandComicProject::getProjectName)
                        .eq(RightHandComicProject::getId, projectId));
        return Objects.isNull(project) ? "" : project.getProjectName();
    }

    private RightHandComicEpisode loadEpisode(Long projectId, Long episodeId) {
        return rightHandComicEpisodeService.getOne(Wrappers.<RightHandComicEpisode>lambdaQuery()
                .select(
                        RightHandComicEpisode::getId,
                        RightHandComicEpisode::getComicTitle,
                        RightHandComicEpisode::getEpisodeNo)
                .eq(RightHandComicEpisode::getId, episodeId)
                .eq(RightHandComicEpisode::getProjectId, projectId));
    }

    private String resolveEpisodeLabel(Long episodeId, RightHandComicEpisode episode) {
        if (Objects.equals(episodeId, MOVIE_EPISODE_ID)) {
            return MOVIE_EPISODE_LABEL;
        }
        if (Objects.isNull(episode)) {
            return "剧集" + episodeId;
        }
        String title = truncateName(sanitizeFileName(episode.getComicTitle()));
        if (StrUtil.isNotBlank(title)) {
            return title;
        }
        return Objects.isNull(episode.getEpisodeNo()) ? "剧集" + episodeId : "第" + episode.getEpisodeNo() + "集";
    }

    private HttpURLConnection openConnection(String fullUrl) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(fullUrl).openConnection();
        connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
        connection.setReadTimeout(READ_TIMEOUT_MS);
        connection.setInstanceFollowRedirects(true);
        int status = connection.getResponseCode();
        if (status < 200 || status >= 300) {
            connection.disconnect();
            throw new IOException("成片源响应异常: HTTP " + status);
        }
        return connection;
    }

    private void copyStream(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[COPY_BUFFER_SIZE];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }
    }

    private String sanitizeFileName(String name) {
        if (StrUtil.isBlank(name)) {
            return "";
        }
        return name.trim().replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_");
    }

    private String truncateName(String name) {
        if (StrUtil.isBlank(name)) {
            return name;
        }
        return name.length() > NAME_MAX_LEN ? name.substring(0, NAME_MAX_LEN) : name;
    }

    private String resolveExt(String url) {
        if (StrUtil.isBlank(url)) {
            return ".mp4";
        }
        String path = url;
        int query = path.indexOf('?');
        if (query >= 0) {
            path = path.substring(0, query);
        }
        int dot = path.lastIndexOf('.');
        int slash = path.lastIndexOf('/');
        if (dot > slash && dot < path.length() - 1) {
            String ext = path.substring(dot);
            if (ext.length() <= 6 && ext.substring(1).matches("[A-Za-z0-9]+")) {
                return ext.toLowerCase();
            }
        }
        return ".mp4";
    }
}
