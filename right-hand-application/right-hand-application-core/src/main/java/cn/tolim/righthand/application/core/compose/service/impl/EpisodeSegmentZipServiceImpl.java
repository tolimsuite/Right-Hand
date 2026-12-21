package cn.tolim.righthand.application.core.compose.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.compose.dto.EpisodeSegmentVideoItem;
import cn.tolim.righthand.application.core.compose.dto.EpisodeSegmentVideosRequest;
import cn.tolim.righthand.application.core.compose.dto.EpisodeSegmentVideosResult;
import cn.tolim.righthand.application.core.compose.dto.EpisodeSegmentZipDownloadRequest;
import cn.tolim.righthand.application.core.compose.service.EpisodeSegmentExportService;
import cn.tolim.righthand.application.core.compose.service.EpisodeSegmentZipService;
import cn.tolim.righthand.application.core.compose.util.AttachmentDownloadNames;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.mapper.RightHandGenRecordMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicEpisodeService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class EpisodeSegmentZipServiceImpl implements EpisodeSegmentZipService {

    private static final String DEL_FLAG_NORMAL = "0";

    private static final int COPY_BUFFER_SIZE = 8192;

    private static final int CONNECT_TIMEOUT_MS = 10_000;

    private static final int READ_TIMEOUT_MS = 120_000;

    private static final int TITLE_MAX_LEN = 40;

    private static final Long MOVIE_EPISODE_ID = 0L;

    private static final String MOVIE_EPISODE_LABEL = "完结";

    private final EpisodeSegmentExportService episodeSegmentExportService;

    private final IRightHandComicProjectService rightHandComicProjectService;

    private final IRightHandComicEpisodeService rightHandComicEpisodeService;

    private final IRightHandStoryboardService rightHandStoryboardService;

    private final RightHandGenRecordMapper rightHandGenRecordMapper;

    private final MediaUrlResolver mediaUrlResolver;

    @Override
    public void streamSegmentsZip(EpisodeSegmentZipDownloadRequest request, HttpServletResponse response) {
        if (Objects.isNull(request)
                || Objects.isNull(request.getProjectId())
                || Objects.isNull(request.getEpisodeId())) {
            log.error(Messages.get("log.application_core.compose.service.impl.episode_segment_zip_service_impl.1"));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.core_compose_service_impl.2"));
        }
        boolean withImages = !Boolean.FALSE.equals(request.getIncludeImages());
        boolean withVideos = !Boolean.FALSE.equals(request.getIncludeVideos());
        boolean withAudios = !Boolean.FALSE.equals(request.getIncludeAudios());
        boolean withSubtitles = !Boolean.FALSE.equals(request.getIncludeSubtitles());

        EpisodeSegmentVideosRequest listRequest = new EpisodeSegmentVideosRequest();
        listRequest.setProjectId(request.getProjectId());
        listRequest.setEpisodeId(request.getEpisodeId());
        EpisodeSegmentVideosResult listResult = episodeSegmentExportService.listSegmentVideos(listRequest);
        if (Objects.isNull(listResult) || CollectionUtil.isEmpty(listResult.getItems())) {
            log.info(Messages.get(
                    "log.application_core.compose.service.impl.episode_segment_zip_service_impl.2",
                    request.getProjectId(),
                    request.getEpisodeId()));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.episode_segment_zip_service_impl.1"));
        }
        Map<Long, String> imageUrlBySb =
                withImages ? loadFinalImageUrls(request.getProjectId(), request.getEpisodeId()) : Map.of();

        String timestamp = DateUtils.dateTimeNow();
        String projectName = loadProjectName(request.getProjectId());
        RightHandComicEpisode episode = Objects.equals(request.getEpisodeId(), MOVIE_EPISODE_ID)
                ? null
                : loadEpisode(request.getProjectId(), request.getEpisodeId());
        String asciiZipName =
                buildAsciiZipName(request.getProjectId(), request.getEpisodeId(), projectName, episode, timestamp);
        String displayZipName =
                buildDisplayZipName(request.getProjectId(), request.getEpisodeId(), projectName, episode, timestamp);
        List<String> failedFiles = new ArrayList<>();
        int fileCount = 0;
        try {
            response.setContentType("application/zip");
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            AttachmentDownloadNames.writeAttachmentHeader(response, asciiZipName, displayZipName);

            try (ZipOutputStream zos = new ZipOutputStream(response.getOutputStream(), StandardCharsets.UTF_8)) {
                zos.setLevel(Deflater.NO_COMPRESSION);
                Set<String> usedNames = new HashSet<>();
                int index = 0;
                for (EpisodeSegmentVideoItem item : listResult.getItems()) {
                    index++;
                    String dir = buildSegmentDir(index, item.getTitle());
                    if (withImages) {
                        String imageUrl = imageUrlBySb.get(item.getStoryboardId());
                        fileCount += putRemoteFile(
                                        zos,
                                        usedNames,
                                        dir + "分镜图" + resolveExt(imageUrl, ".png"),
                                        imageUrl,
                                        failedFiles)
                                ? 1
                                : 0;
                    }
                    if (withVideos) {
                        String videoUrl = item.getVideoUrl();
                        fileCount += putRemoteFile(
                                        zos,
                                        usedNames,
                                        dir + "视频" + resolveExt(videoUrl, ".mp4"),
                                        videoUrl,
                                        failedFiles)
                                ? 1
                                : 0;
                    }
                    if (withAudios) {
                        fileCount += putRemoteFile(
                                        zos,
                                        usedNames,
                                        dir + "配音" + resolveExt(item.getAudioUrl(), ".mp3"),
                                        item.getAudioUrl(),
                                        failedFiles)
                                ? 1
                                : 0;
                    }
                    if (withSubtitles && StrUtil.isNotBlank(item.getSubtitle())) {
                        putTextFile(zos, usedNames, dir + "字幕.txt", item.getSubtitle());
                        fileCount++;
                    }
                }
                putTextFile(
                        zos,
                        usedNames,
                        "导出说明.txt",
                        buildManifest(request, listResult.getItems().size(), fileCount, failedFiles));
                zos.finish();
            }
            log.info(Messages.get(
                    "log.application_core.compose.service.impl.episode_segment_zip_service_impl.3",
                    request.getProjectId(),
                    request.getEpisodeId(),
                    fileCount,
                    failedFiles.size()));
        } catch (IOException ex) {
            log.warn(Messages.get(
                    "log.application_core.compose.service.impl.episode_segment_zip_service_impl.4",
                    request.getProjectId(),
                    request.getEpisodeId(),
                    ex.getMessage()));
        }
    }

    private String buildAsciiZipName(
            Long projectId, Long episodeId, String projectName, RightHandComicEpisode episode, String timestamp) {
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
        return truncateName(projectToken) + "_" + episodeToken + "_" + timestamp + ".zip";
    }

    private String buildDisplayZipName(
            Long projectId, Long episodeId, String projectName, RightHandComicEpisode episode, String timestamp) {
        String displayProject = truncateName(sanitizeFileName(projectName));
        if (StrUtil.isBlank(displayProject)) {
            displayProject = "项目" + projectId;
        }
        String episodeLabel = resolveEpisodeLabel(episodeId, episode);
        return displayProject + "_" + episodeLabel + "_" + timestamp + ".zip";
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

    private String truncateName(String name) {
        if (StrUtil.isBlank(name)) {
            return name;
        }
        return name.length() > TITLE_MAX_LEN ? name.substring(0, TITLE_MAX_LEN) : name;
    }

    private Map<Long, String> loadFinalImageUrls(Long projectId, Long episodeId) {
        Long userId = SecurityUtils.getUserId();
        List<RightHandStoryboard> storyboards =
                rightHandStoryboardService.list(Wrappers.<RightHandStoryboard>lambdaQuery()
                        .select(RightHandStoryboard::getId, RightHandStoryboard::getFinalImageId)
                        .eq(RightHandStoryboard::getProjectId, projectId)
                        .eq(RightHandStoryboard::getEpisodeId, episodeId)
                        .eq(RightHandStoryboard::getUserId, userId)
                        .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                        .isNotNull(RightHandStoryboard::getFinalImageId));
        Map<Long, String> result = new HashMap<>();
        if (CollectionUtil.isEmpty(storyboards)) {
            return result;
        }
        Set<Long> imageIds = new LinkedHashSet<>();
        for (RightHandStoryboard sb : storyboards) {
            imageIds.add(sb.getFinalImageId());
        }
        List<RightHandGenRecord> records =
                rightHandGenRecordMapper.selectList(new LambdaQueryWrapper<RightHandGenRecord>()
                        .select(RightHandGenRecord::getId, RightHandGenRecord::getFileUrl)
                        .in(RightHandGenRecord::getId, imageIds)
                        .eq(RightHandGenRecord::getUserId, userId)
                        .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL)
                        .isNotNull(RightHandGenRecord::getFileUrl));
        Map<Long, String> urlByRecordId = new HashMap<>();
        for (RightHandGenRecord record : records) {
            urlByRecordId.put(record.getId(), record.getFileUrl());
        }
        for (RightHandStoryboard sb : storyboards) {
            String url = urlByRecordId.get(sb.getFinalImageId());
            if (StrUtil.isNotBlank(url)) {
                result.put(sb.getId(), url);
            }
        }
        return result;
    }

    private boolean putRemoteFile(
            ZipOutputStream zos, Set<String> usedNames, String entryName, String url, List<String> failedFiles)
            throws IOException {
        if (StrUtil.isBlank(url)) {
            return false;
        }
        String fullUrl = mediaUrlResolver.toFullUrl(url);
        String uniqueName = uniqueEntryName(usedNames, entryName);
        HttpURLConnection connection = null;
        try {
            connection = openConnection(fullUrl);
            try (InputStream in = connection.getInputStream()) {
                zos.putNextEntry(new ZipEntry(uniqueName));
                copyStream(in, zos);
                zos.closeEntry();
                return true;
            }
        } catch (IOException ex) {
            if (isResponseBroken(ex)) {
                throw ex;
            }
            log.warn(Messages.get(
                    "log.application_core.compose.service.impl.episode_segment_zip_service_impl.5",
                    uniqueName,
                    fullUrl,
                    ex.getMessage()));
            failedFiles.add(uniqueName);
            usedNames.remove(uniqueName);
            return false;
        } finally {
            if (Objects.nonNull(connection)) {
                connection.disconnect();
            }
        }
    }

    private void putTextFile(ZipOutputStream zos, Set<String> usedNames, String entryName, String content)
            throws IOException {
        zos.putNextEntry(new ZipEntry(uniqueEntryName(usedNames, entryName)));
        zos.write(content.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    private HttpURLConnection openConnection(String fullUrl) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(fullUrl).openConnection();
        connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
        connection.setReadTimeout(READ_TIMEOUT_MS);
        connection.setInstanceFollowRedirects(true);
        int status = connection.getResponseCode();
        if (status < 200 || status >= 300) {
            connection.disconnect();
            throw new IOException(
                    Messages.get("error.application_core.compose.service.impl.episode_segment_zip_service_impl.2"));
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

    private boolean isResponseBroken(IOException ex) {
        String message = StrUtil.blankToDefault(ex.getMessage(), "").toLowerCase();
        return message.contains("broken pipe")
                || message.contains("connection reset by peer")
                || message.contains("connection abort")
                || ex.getClass().getName().contains("ClientAbort");
    }

    private String buildSegmentDir(int index, String title) {
        String safeTitle = sanitizeFileName(title);
        String prefix = String.format("分镜%02d", index);
        if (StrUtil.isBlank(safeTitle)) {
            return prefix + "/";
        }
        if (safeTitle.length() > TITLE_MAX_LEN) {
            safeTitle = safeTitle.substring(0, TITLE_MAX_LEN);
        }
        return prefix + "_" + safeTitle + "/";
    }

    private String sanitizeFileName(String name) {
        if (StrUtil.isBlank(name)) {
            return "";
        }
        return name.trim().replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_");
    }

    private String resolveExt(String url, String defaultExt) {
        if (StrUtil.isBlank(url)) {
            return defaultExt;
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
        return defaultExt;
    }

    private String uniqueEntryName(Set<String> usedNames, String entryName) {
        String candidate = entryName;
        int seq = 2;
        while (!usedNames.add(candidate)) {
            int dot = entryName.lastIndexOf('.');
            candidate = dot > 0
                    ? entryName.substring(0, dot) + "(" + seq + ")" + entryName.substring(dot)
                    : entryName + "(" + seq + ")";
            seq++;
        }
        return candidate;
    }

    private String buildManifest(
            EpisodeSegmentZipDownloadRequest request, int segments, int fileCount, List<String> failedFiles) {
        StringBuilder sb = new StringBuilder();
        sb.append("导出时间: ").append(DateUtils.getTime()).append('\n');
        sb.append("项目ID: ")
                .append(request.getProjectId())
                .append("  剧集ID: ")
                .append(request.getEpisodeId())
                .append('\n');
        sb.append("分镜段数: ").append(segments).append('\n');
        sb.append("成功文件数: ").append(fileCount).append('\n');
        if (CollectionUtil.isEmpty(failedFiles)) {
            sb.append("全部素材导出成功。\n");
        } else {
            sb.append("以下素材拉取失败（可稍后重试单独下载）:\n");
            for (String failed : failedFiles) {
                sb.append("  - ").append(failed).append('\n');
            }
        }
        return sb.toString();
    }
}
