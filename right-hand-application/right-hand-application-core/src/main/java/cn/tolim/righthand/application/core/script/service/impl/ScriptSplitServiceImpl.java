package cn.tolim.righthand.application.core.script.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.tolim.righthand.application.core.enums.ProjectTypeEnum;
import cn.tolim.righthand.application.core.enums.ScriptStatusEnum;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicScript;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicEpisodeService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicScriptService;
import cn.tolim.righthand.application.core.project.service.IProjectContentGuardService;
import cn.tolim.righthand.application.core.script.dto.ScriptSplitPreviewRequest;
import cn.tolim.righthand.application.core.script.helper.ScriptEpisodeSplitter;
import cn.tolim.righthand.application.core.script.helper.ScriptEpisodeSplitter.EpisodeSegment;
import cn.tolim.righthand.application.core.script.service.IScriptSplitService;
import cn.tolim.righthand.application.core.script.service.ScriptLimitsService;
import cn.tolim.righthand.application.core.script.vo.ScriptSplitConfirmVO;
import cn.tolim.righthand.application.core.script.vo.ScriptSplitEpisodeItemVO;
import cn.tolim.righthand.application.core.script.vo.ScriptSplitPreviewVO;
import cn.tolim.righthand.support.exception.ServiceException;
import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
@RequiredArgsConstructor
public class ScriptSplitServiceImpl implements IScriptSplitService {

    private static final String DEL_FLAG_NORMAL = "0";

    private static final int EPISODE_STATUS_DRAFT = 0;

    private static final int MAX_EPISODES = 200;

    private static final int DESCRIPTION_LENGTH = 20;

    private static final int TITLE_MAX_LENGTH = 50;

    private static final Pattern HTML_TAG_PATTERN = Pattern.compile("</?[a-zA-Z][a-zA-Z0-9]*(\\s[^<>]*)?/?>");

    private static final Pattern BR_TAG_PATTERN = Pattern.compile("(?i)</?br\\s*/?>");

    private final IRightHandComicProjectService rightHandComicProjectService;

    private final IRightHandComicEpisodeService rightHandComicEpisodeService;

    private final IRightHandComicScriptService rightHandComicScriptService;

    private final TransactionTemplate transactionTemplate;

    private final IProjectContentGuardService projectContentGuardService;
    private final ScriptLimitsService scriptLimitsService;
    private final JdbcTemplate jdbcTemplate;

    @Override
    public ScriptSplitPreviewVO previewSplit(ScriptSplitPreviewRequest request, Long userId) {
        validateProject(request.getProjectId(), userId, false);
        List<EpisodeSegment> segments = parseAndValidate(request);

        long firstEpisodeNo = resolveNextEpisodeNo(request.getProjectId());
        List<ScriptSplitEpisodeItemVO> items = new ArrayList<>(segments.size());
        int totalChars = 0;
        for (EpisodeSegment segment : segments) {
            ScriptSplitEpisodeItemVO item = new ScriptSplitEpisodeItemVO();
            item.setEpisodeNo(Math.toIntExact(firstEpisodeNo + segment.getSequenceNo() - 1));
            item.setTitle(resolveTitle(segment));
            item.setDescription(ScriptEpisodeSplitter.summarize(segment.getContent(), DESCRIPTION_LENGTH));
            int charCount = ScriptLimitsService.countChars(segment.getContent());
            item.setCharCount(charCount);
            totalChars += charCount;
            items.add(item);
        }
        ScriptSplitPreviewVO result = new ScriptSplitPreviewVO();
        result.setTotalEpisodes(items.size());
        result.setFirstEpisodeNo(firstEpisodeNo);
        result.setTotalCharCount(totalChars);
        result.setEpisodeKeyword(
                StrUtil.blankToDefault(request.getEpisodeKeyword(), "第一集").trim());
        result.setItems(items);
        return result;
    }

    @Override
    public ScriptSplitConfirmVO confirmSplit(ScriptSplitPreviewRequest request, Long userId) {
        return transactionTemplate.execute(status -> {
            RightHandComicProject project = validateProject(request.getProjectId(), userId, true);
            String normalizedText = request.getScriptText().replace("\\r\\n", "\\n");
            String keyword =
                    StrUtil.blankToDefault(request.getEpisodeKeyword(), "第一集").trim();
            String digest = DigestUtil.sha256Hex(keyword + "\\n" + normalizedText);
            List<String> receipts = jdbcTemplate.queryForList(
                    "SELECT result_json FROM right_hand_script_import_receipt WHERE project_id = ? AND content_hash = ?",
                    String.class,
                    request.getProjectId(),
                    digest);
            if (!receipts.isEmpty()) {
                return JSON.parseObject(receipts.get(0), ScriptSplitConfirmVO.class);
            }
            projectContentGuardService.assertProjectEditable(request.getProjectId());
            List<EpisodeSegment> segments = parseAndValidate(request);
            long firstEpisodeNo = resolveNextEpisodeNo(request.getProjectId());
            if (request.getFirstEpisodeNo() != null
                    && !request.getFirstEpisodeNo().equals(firstEpisodeNo)) {
                throw new ServiceException("剧集列表已变化，请重新预览再导入");
            }
            ScriptSplitConfirmVO result = doConfirmSplit(request, userId, segments, project, firstEpisodeNo);
            jdbcTemplate.update(
                    "INSERT INTO right_hand_script_import_receipt(project_id, content_hash, result_json) VALUES (?, ?, ?)",
                    request.getProjectId(),
                    digest,
                    JSON.toJSONString(result));
            return result;
        });
    }

    private ScriptSplitConfirmVO doConfirmSplit(
            ScriptSplitPreviewRequest request,
            Long userId,
            List<EpisodeSegment> segments,
            RightHandComicProject project,
            long nextEpisodeNo) {

        List<ScriptSplitConfirmVO.CreatedEpisodeVO> created = new ArrayList<>(segments.size());
        Date now = new Date();
        for (EpisodeSegment segment : segments) {
            String title = resolveTitle(segment);
            String description = ScriptEpisodeSplitter.summarize(segment.getContent(), DESCRIPTION_LENGTH);
            RightHandComicEpisode episode = new RightHandComicEpisode();
            episode.setProjectId(request.getProjectId());
            episode.setUserId(userId);
            episode.setEpisodeNo(nextEpisodeNo);
            episode.setComicTitle(title);
            episode.setComicDesc(description);
            episode.setGenMode(project.getDefaultGenMode());
            episode.setCreationMode(project.getDefaultCreationMode());
            episode.setStatus(EPISODE_STATUS_DRAFT);
            episode.setDelFlag(DEL_FLAG_NORMAL);
            episode.setCreateTime(now);
            episode.setCreateBy(String.valueOf(userId));
            if (!rightHandComicEpisodeService.save(episode)) {
                throw new ServiceException("创建剧集失败");
            }

            RightHandComicScript script = new RightHandComicScript();
            script.setProjectId(request.getProjectId());
            script.setEpisodeId(episode.getId());
            script.setUserId(userId);
            script.setOriginalText(segment.getContent());
            script.setComicVersion(1);
            script.setStatus(ScriptStatusEnum.IN_USE.getValue());
            script.setIsExtracted(0);
            script.setDelFlag(DEL_FLAG_NORMAL);
            script.setCreateTime(now);
            script.setCreateBy(String.valueOf(userId));
            if (!rightHandComicScriptService.save(script)) {
                throw new ServiceException("保存剧本失败");
            }

            ScriptSplitConfirmVO.CreatedEpisodeVO item = new ScriptSplitConfirmVO.CreatedEpisodeVO();
            item.setEpisodeId(episode.getId());
            item.setEpisodeNo(nextEpisodeNo);
            item.setTitle(title);
            item.setDescription(description);
            item.setScriptId(script.getId());
            created.add(item);
            nextEpisodeNo++;
        }
        log.info("剧本分集入库完成, projectId={}, userId={}, episodes={}", request.getProjectId(), userId, created.size());
        ScriptSplitConfirmVO result = new ScriptSplitConfirmVO();
        result.setTotalEpisodes(created.size());
        result.setEpisodes(created);
        return result;
    }

    private RightHandComicProject validateProject(Long projectId, Long userId, boolean lock) {
        RightHandComicProject project =
                rightHandComicProjectService.getOne(Wrappers.<RightHandComicProject>lambdaQuery()
                        .select(
                                RightHandComicProject::getId,
                                RightHandComicProject::getUserId,
                                RightHandComicProject::getProjectType,
                                RightHandComicProject::getDefaultGenMode,
                                RightHandComicProject::getDefaultCreationMode)
                        .eq(RightHandComicProject::getId, projectId)
                        .eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL)
                        .last(lock, "FOR UPDATE"));
        if (Objects.isNull(project) || !Objects.equals(project.getUserId(), userId)) {
            log.error("剧本分集项目缺失或越权, projectId={}, userId={}", projectId, userId);
            throw new ServiceException("项目不存在");
        }
        if (!Objects.equals(ProjectTypeEnum.SERIES.getValue(), project.getProjectType())) {
            log.info("剧本分集拒绝非剧集项目, projectId={}, projectType={}", projectId, project.getProjectType());
            throw new ServiceException("仅剧集可分集");
        }
        return project;
    }

    private List<EpisodeSegment> parseAndValidate(ScriptSplitPreviewRequest request) {
        String text = request.getScriptText();
        if (text.length() > 4_000_000) {
            throw new ServiceException("剧本文本过大，请删减后重试");
        }
        assertOnlyLineBreakHtml(text);
        ScriptLimitsService.Limits limits = scriptLimitsService.current();
        ScriptLimitsService.validate(text, limits.seriesMaxChars(), "整篇剧本");
        int malformedHeading = ScriptEpisodeSplitter.firstMalformedHeadingLine(text, request.getEpisodeKeyword());
        if (malformedHeading > 0) {
            String sample =
                    StrUtil.blankToDefault(request.getEpisodeKeyword(), "第一集").trim();
            throw new ServiceException("第" + malformedHeading + "行分集标题格式不符，请统一使用「" + sample + "」的格式，并将标题单独写在一行");
        }
        List<EpisodeSegment> segments = ScriptEpisodeSplitter.split(text, request.getEpisodeKeyword());
        if (CollectionUtil.isEmpty(segments)) {
            log.info("剧本分集未命中分集词, projectId={}, keyword={}", request.getProjectId(), request.getEpisodeKeyword());
            throw new ServiceException("未找到分集标题，请将第一集、第二集等标题单独写在一行");
        }
        if (segments.size() > MAX_EPISODES) {
            log.info(
                    "剧本分集集数超限, projectId={}, episodes={}, max={}",
                    request.getProjectId(),
                    segments.size(),
                    MAX_EPISODES);
            throw new ServiceException("分集过多");
        }
        for (EpisodeSegment segment : segments) {
            String ordinal = segment.getRawOrdinal();
            int expected = segment.getSequenceNo();
            if (ordinal != null && !matchesOrdinal(ordinal, expected)) {
                throw new ServiceException(
                        "第" + segment.getHeadingLine() + "行集号为" + ordinal + "，预期第" + expected + "集，请检查重复、缺失或乱序");
            }
            if (!segment.isBodyPresent() || ScriptLimitsService.countChars(segment.getContent()) == 0) {
                throw new ServiceException("第" + segment.getHeadingLine() + "行的第" + expected + "集没有正文");
            }
            ScriptLimitsService.validate(segment.getContent(), limits.episodeMaxChars(), "第" + expected + "集剧本");
        }
        return segments;
    }

    private String resolveTitle(EpisodeSegment segment) {
        String title = segment.getTitle();
        if (StrUtil.isBlank(title)) {
            return "第" + segment.getSequenceNo() + "集";
        }
        String trimmed = title.trim();
        return trimmed.length() > TITLE_MAX_LENGTH ? trimmed.substring(0, TITLE_MAX_LENGTH) : trimmed;
    }

    private long resolveNextEpisodeNo(Long projectId) {
        RightHandComicEpisode latest = rightHandComicEpisodeService.getOne(Wrappers.<RightHandComicEpisode>lambdaQuery()
                .select(RightHandComicEpisode::getId, RightHandComicEpisode::getEpisodeNo)
                .eq(RightHandComicEpisode::getProjectId, projectId)
                .eq(RightHandComicEpisode::getDelFlag, DEL_FLAG_NORMAL)
                .orderByDesc(RightHandComicEpisode::getEpisodeNo)
                .last("LIMIT 1"));
        if (Objects.isNull(latest) || Objects.isNull(latest.getEpisodeNo())) {
            return 1L;
        }
        return latest.getEpisodeNo() + 1L;
    }

    private void assertOnlyLineBreakHtml(String text) {
        String stripped = BR_TAG_PATTERN.matcher(text).replaceAll("");
        if (HTML_TAG_PATTERN.matcher(stripped).find()) {
            log.info("剧本分集含非法 HTML 标签, contentLen={}", text.length());
            throw new ServiceException("标签格式有误");
        }
    }

    private boolean matchesOrdinal(String rawOrdinal, int expected) {
        if (rawOrdinal.matches("[0-9]+")) {
            return rawOrdinal.replaceFirst("^0+(?!$)", "").equals(Integer.toString(expected));
        }
        String normal = cn.hutool.core.convert.NumberChineseFormatter.format(expected, false);
        if (normal.startsWith("一十")) {
            normal = normal.substring(1);
        }
        return rawOrdinal.equals(normal)
                || (normal.startsWith("十") && rawOrdinal.equals("一" + normal))
                || (expected == 2 && "两".equals(rawOrdinal))
                || (expected == 200 && "两百".equals(rawOrdinal));
    }
}
