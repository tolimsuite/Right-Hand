package cn.tolim.righthand.application.core.rps.helper;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandScenePlot;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboardShotGroupPlan;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class StoryboardShotGroupPlanParser {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    public static final String STATUS_PENDING = "PENDING";

    private static final int DETAIL_CONTEXT_CHARS = 20;

    private static final int DETAIL_TEXT_LIMIT = 80;

    private static final Map<Character, Character> PUNCT_FOLD_MAP = buildPunctFoldMap();

    public List<RightHandStoryboardShotGroupPlan> parse(
            String llmOutput, Long taskId, RightHandScenePlot plot, Long userId) {
        if (StrUtil.isBlank(llmOutput)) {
            log.error(Messages.get(
                    "log.application_core.rps.helper.storyboard_shot_group_plan_parser.1",
                    plot.getId(),
                    plot.getSceneCode()));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.helper.storyboard_shot_group_plan_parser.1"));
        }

        String trimmed = llmOutput.trim();
        if (trimmed.startsWith("```") || trimmed.startsWith("[")) {
            log.error(Messages.get(
                    "log.application_core.rps.helper.storyboard_shot_group_plan_parser.2",
                    plot.getId(),
                    StrUtil.sub(trimmed, 0, 50)));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.helper.storyboard_shot_group_plan_parser.2"));
        }
        if (trimmed.charAt(0) != '{' || trimmed.charAt(trimmed.length() - 1) != '}') {
            log.error(Messages.get(
                    "log.application_core.rps.helper.storyboard_shot_group_plan_parser.3",
                    plot.getId(),
                    StrUtil.sub(trimmed, 0, 30),
                    StrUtil.sub(trimmed, -30, trimmed.length())));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.helper.storyboard_shot_group_plan_parser.2"));
        }

        JsonNode root;
        try {
            root = OBJECT_MAPPER.readTree(trimmed);
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.rps.helper.storyboard_shot_group_plan_parser.4",
                            plot.getId(),
                            plot.getSceneCode(),
                            StrUtil.sub(trimmed, 0, 200)),
                    e);
            throw new ServiceException(
                    Messages.get("error.application_core.rps.helper.storyboard_shot_group_plan_parser.2"));
        }

        if (root == null || !root.isObject()) {
            log.error(Messages.get(
                    "log.application_core.rps.helper.storyboard_shot_group_plan_parser.5",
                    plot.getId(),
                    plot.getSceneCode()));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.helper.storyboard_shot_group_plan_parser.2"));
        }
        if (root.size() != 1 || !root.has("shotGroups")) {
            log.error(Messages.get(
                    "log.application_core.rps.helper.storyboard_shot_group_plan_parser.6",
                    plot.getId(),
                    plot.getSceneCode(),
                    root.size()));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.helper.storyboard_shot_group_plan_parser.2"));
        }

        JsonNode shotGroupsNode = root.get("shotGroups");
        if (shotGroupsNode == null || !shotGroupsNode.isArray() || shotGroupsNode.isEmpty()) {
            log.error(Messages.get(
                    "log.application_core.rps.helper.storyboard_shot_group_plan_parser.7",
                    plot.getId(),
                    plot.getSceneCode()));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.helper.storyboard_shot_group_plan_parser.2"));
        }

        String originalPlot = StrUtil.nullToEmpty(plot.getPlotContent());
        NormalizedText normOriginal = buildNormalizedText(originalPlot);
        Set<String> originalDialogueSet = parseStringSet(plot.getKeyDialogues());
        List<String> originalDialogueList = parseStringList(plot.getKeyDialogues());
        Set<String> originalDialogueCanonSet = new HashSet<>();
        for (String dialogue : originalDialogueList) {
            if (StrUtil.isNotBlank(dialogue)) {
                originalDialogueCanonSet.add(canonicalize(dialogue.trim()));
            }
        }

        List<RightHandStoryboardShotGroupPlan> plans = new ArrayList<>(shotGroupsNode.size());
        int expectedIndex = 1;
        int plotCursor = 0;
        StringBuilder combinedCanonPlot = new StringBuilder();
        Set<String> coveredDialogueSet = new HashSet<>();
        for (JsonNode groupNode : shotGroupsNode) {
            RightHandStoryboardShotGroupPlan plan = parseGroup(groupNode, taskId, plot, userId);

            if (plan.getGroupIndex() != expectedIndex) {
                log.error(Messages.get(
                        "log.application_core.rps.helper.storyboard_shot_group_plan_parser.8",
                        plot.getId(),
                        expectedIndex,
                        plan.getGroupIndex(),
                        plan.getGroupCode()));
                throw new ServiceException(
                        Messages.get("error.application_core.rps.helper.storyboard_shot_group_plan_parser.3"));
            }
            expectedIndex++;

            String normGroup = canonicalize(plan.getPlotContent());
            if (StrUtil.isNotEmpty(normOriginal.text) && StrUtil.isNotEmpty(normGroup)) {
                if (!normOriginal.text.contains(normGroup)) {
                    String detail =
                            buildMismatchDetail(originalPlot, normOriginal, plotCursor, normGroup, plan.getGroupCode());
                    log.error(Messages.get(
                            "log.application_core.rps.helper.storyboard_shot_group_plan_parser.9",
                            plot.getId(),
                            plan.getGroupCode(),
                            StrUtil.sub(normGroup, 0, 60),
                            detail));
                    throw new ServiceException(Messages.get(
                                    "error.application_core.rps.helper.storyboard_shot_group_plan_parser.4"))
                            .setDetailMessage(detail);
                }
                int foundIndex = normOriginal.text.indexOf(normGroup, plotCursor);
                if (foundIndex < 0) {
                    String detail = "镜头组 " + plan.getGroupCode()
                            + " 的 plotContent 在原文中的位置早于上一组结束位置，镜头组顺序必须与原文时间顺序一致。该组内容开头："
                            + StrUtil.sub(normGroup, 0, DETAIL_TEXT_LIMIT);
                    log.error(Messages.get(
                            "log.application_core.rps.helper.storyboard_shot_group_plan_parser.10",
                            plot.getId(),
                            plan.getGroupCode(),
                            plotCursor,
                            StrUtil.sub(normGroup, 0, 60)));
                    throw new ServiceException(Messages.get(
                                    "error.application_core.rps.helper.storyboard_shot_group_plan_parser.5"))
                            .setDetailMessage(detail);
                }
                if (foundIndex > plotCursor) {
                    String skippedRaw = originalPlot.substring(
                            normOriginal.rawStart[plotCursor], normOriginal.rawStart[foundIndex]);
                    String detail = "镜头组 " + plan.getGroupCode() + " 之前有原文片段未被任何镜头组覆盖："
                            + StrUtil.sub(skippedRaw, 0, DETAIL_TEXT_LIMIT);
                    log.error(Messages.get(
                            "log.application_core.rps.helper.storyboard_shot_group_plan_parser.11",
                            plot.getId(),
                            plan.getGroupCode(),
                            StrUtil.sub(skippedRaw, 0, 60)));
                    throw new ServiceException(Messages.get(
                                    "error.application_core.rps.helper.storyboard_shot_group_plan_parser.6"))
                            .setDetailMessage(detail);
                }
                int rawFrom = normOriginal.rawStart[foundIndex];
                int rawTo = normOriginal.rawEnd[foundIndex + normGroup.length() - 1];
                String backfilled = originalPlot.substring(rawFrom, rawTo);
                if (!Objects.equals(normalizeWhitespace(plan.getPlotContent()), normalizeWhitespace(backfilled))) {
                    log.warn(Messages.get(
                            "log.application_core.rps.helper.storyboard_shot_group_plan_parser.12",
                            plot.getId(),
                            plan.getGroupCode(),
                            StrUtil.sub(plan.getPlotContent(), 0, 40),
                            StrUtil.sub(backfilled, 0, 40)));
                }
                plan.setPlotContent(backfilled);
                plotCursor = foundIndex + normGroup.length();
                combinedCanonPlot.append(normGroup);
            }

            List<String> groupDialogues = parseStringList(plan.getKeyDialoguesJson());
            if (CollectionUtil.isNotEmpty(groupDialogues)) {
                for (String dialogue : groupDialogues) {
                    if (StrUtil.isBlank(dialogue)) {
                        continue;
                    }
                    String trimmedDialogue = dialogue.trim();
                    String canonDialogue = canonicalize(trimmedDialogue);
                    boolean fromOriginalDialogues = originalDialogueSet.contains(trimmedDialogue)
                            || originalDialogueCanonSet.contains(canonDialogue);
                    boolean fromPlotContent = StrUtil.isNotEmpty(normOriginal.text)
                            && StrUtil.isNotEmpty(canonDialogue)
                            && normOriginal.text.contains(canonDialogue);
                    if (!fromOriginalDialogues && !fromPlotContent) {
                        String detail = "镜头组 " + plan.getGroupCode()
                                + " 的台词不在输入 keyDialogues 或 plotContent 原文中，禁止改写台词："
                                + StrUtil.sub(trimmedDialogue, 0, DETAIL_TEXT_LIMIT);
                        log.error(Messages.get(
                                "log.application_core.rps.helper.storyboard_shot_group_plan_parser.13",
                                plot.getId(),
                                plan.getGroupCode(),
                                StrUtil.sub(trimmedDialogue, 0, 40)));
                        throw new ServiceException(Messages.get(
                                        "error.application_core.rps.helper.storyboard_shot_group_plan_parser.7"))
                                .setDetailMessage(detail);
                    }
                    coveredDialogueSet.add(canonDialogue);
                }
            }

            plans.add(plan);
        }
        if (StrUtil.isNotEmpty(normOriginal.text) && plotCursor < normOriginal.text.length()) {
            String remainingRaw = originalPlot.substring(normOriginal.rawStart[plotCursor]);
            String detail = "原文结尾这一段未被任何镜头组覆盖：" + StrUtil.sub(remainingRaw, 0, DETAIL_TEXT_LIMIT);
            log.error(Messages.get(
                    "log.application_core.rps.helper.storyboard_shot_group_plan_parser.14",
                    plot.getId(),
                    plot.getSceneCode(),
                    StrUtil.sub(remainingRaw, 0, 60)));
            throw new ServiceException(
                            Messages.get("error.application_core.rps.helper.storyboard_shot_group_plan_parser.6"))
                    .setDetailMessage(detail);
        }
        validateDialogueCoverage(plot, originalDialogueList, coveredDialogueSet, combinedCanonPlot.toString());

        log.info(Messages.get(
                "log.application_core.rps.helper.storyboard_shot_group_plan_parser.15",
                plot.getId(),
                plot.getSceneCode(),
                plans.size()));
        return plans;
    }

    private void validateDialogueCoverage(
            RightHandScenePlot plot,
            List<String> originalDialogues,
            Set<String> coveredDialogueSet,
            String combinedCanonPlot) {
        if (CollectionUtil.isEmpty(originalDialogues)) {
            return;
        }
        for (String dialogue : originalDialogues) {
            if (StrUtil.isBlank(dialogue)) {
                continue;
            }
            String canonDialogue = canonicalize(dialogue.trim());
            if (StrUtil.isEmpty(canonDialogue)) {
                continue;
            }
            boolean inDialogueField = coveredDialogueSet.contains(canonDialogue);
            boolean inGroupPlot = StrUtil.isNotEmpty(combinedCanonPlot) && combinedCanonPlot.contains(canonDialogue);
            if (!inDialogueField && !inGroupPlot) {
                String detail =
                        "原文关键台词未出现在任何镜头组的 keyDialogues 或 plotContent 中：" + StrUtil.sub(dialogue, 0, DETAIL_TEXT_LIMIT);
                log.error(Messages.get(
                        "log.application_core.rps.helper.storyboard_shot_group_plan_parser.16",
                        plot.getId(),
                        plot.getSceneCode(),
                        StrUtil.sub(dialogue, 0, 40)));
                throw new ServiceException(
                                Messages.get("error.application_core.rps.helper.storyboard_shot_group_plan_parser.8"))
                        .setDetailMessage(detail);
            }
        }
    }

    private String buildMismatchDetail(
            String originalPlot, NormalizedText normOriginal, int plotCursor, String normGroup, String groupCode) {
        int maxPrefix = Math.max(0, Math.min(normGroup.length(), normOriginal.text.length() - plotCursor));
        int prefix = 0;
        while (prefix < maxPrefix && normOriginal.text.charAt(plotCursor + prefix) == normGroup.charAt(prefix)) {
            prefix++;
        }
        int divergeNormPos = plotCursor + prefix;
        String originalCtx;
        if (divergeNormPos < normOriginal.text.length()) {
            int ctxFromNorm = Math.max(plotCursor, divergeNormPos - DETAIL_CONTEXT_CHARS);
            int ctxToNorm = Math.min(normOriginal.text.length() - 1, divergeNormPos + DETAIL_CONTEXT_CHARS);
            originalCtx = originalPlot.substring(normOriginal.rawStart[ctxFromNorm], normOriginal.rawEnd[ctxToNorm]);
        } else {
            originalCtx = "(原文在此处已结束)";
        }
        String groupCtx = StrUtil.sub(
                normGroup,
                Math.max(0, prefix - DETAIL_CONTEXT_CHARS),
                Math.min(normGroup.length(), prefix + DETAIL_CONTEXT_CHARS));
        return "镜头组 " + groupCode + " 的 plotContent 与原文不一致。原文此处为「" + originalCtx
                + "」，你的输出对应位置为「" + groupCtx
                + "」。plotContent 必须逐字照搬输入原文，包括【】「」等标点，禁止替换、改写、增删任何字符。";
    }

    private RightHandStoryboardShotGroupPlan parseGroup(
            JsonNode groupNode, Long taskId, RightHandScenePlot plot, Long userId) {
        String groupCode = textOrDefault(groupNode, "groupCode", null);
        Integer groupIndex = intOrDefault(groupNode, "groupIndex", null);
        String plotContent = textOrDefault(groupNode, "plotContent", null);
        JsonNode charactersNode = groupNode.get("characters");
        JsonNode keyDialoguesNode = groupNode.get("keyDialogues");

        if (StrUtil.isBlank(groupCode)) {
            log.error(
                    Messages.get("log.application_core.rps.helper.storyboard_shot_group_plan_parser.17", plot.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.helper.storyboard_shot_group_plan_parser.2"));
        }
        if (groupIndex == null) {
            log.error(Messages.get(
                    "log.application_core.rps.helper.storyboard_shot_group_plan_parser.18", plot.getId(), groupCode));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.helper.storyboard_shot_group_plan_parser.2"));
        }
        if (StrUtil.isBlank(plotContent)) {
            log.error(Messages.get(
                    "log.application_core.rps.helper.storyboard_shot_group_plan_parser.19",
                    plot.getId(),
                    groupCode,
                    fieldNames(groupNode),
                    StrUtil.sub(groupNode.toString(), 0, 200)));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.helper.storyboard_shot_group_plan_parser.2"));
        }
        if (charactersNode == null || !charactersNode.isArray()) {
            log.error(Messages.get(
                    "log.application_core.rps.helper.storyboard_shot_group_plan_parser.20", plot.getId(), groupCode));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.helper.storyboard_shot_group_plan_parser.2"));
        }
        if (keyDialoguesNode == null || !keyDialoguesNode.isArray()) {
            log.error(Messages.get(
                    "log.application_core.rps.helper.storyboard_shot_group_plan_parser.21", plot.getId(), groupCode));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.helper.storyboard_shot_group_plan_parser.2"));
        }

        RightHandStoryboardShotGroupPlan plan = new RightHandStoryboardShotGroupPlan();
        plan.setTaskId(taskId);
        plan.setProjectId(plot.getProjectId());
        plan.setEpisodeId(plot.getEpisodeId());
        plan.setUserId(userId);
        plan.setScenePlotId(plot.getId());
        plan.setSceneId(plot.getSceneId());
        plan.setSourceSceneCode(plot.getSceneCode());
        plan.setGroupCode(groupCode);
        plan.setGroupIndex(groupIndex);
        plan.setDisplayCode(buildDisplayCode(plot.getSceneCode(), groupIndex));
        plan.setPlotContent(plotContent);
        plan.setCharactersJson(serializeArray(groupNode, "characters"));
        plan.setKeyDialoguesJson(serializeArray(groupNode, "keyDialogues"));
        plan.setSplitReason(textOrDefault(groupNode, "splitReason", null));
        plan.setPreviousSummary(textOrDefault(groupNode, "previousSummary", null));
        plan.setNextSummary(textOrDefault(groupNode, "nextSummary", null));
        plan.setStatus(STATUS_PENDING);
        plan.setDelFlag("0");
        return plan;
    }

    private String buildDisplayCode(String sceneCode, int groupIndex) {
        if (StrUtil.isBlank(sceneCode)) {
            return null;
        }
        try {
            int sceneNum = Integer.parseInt(sceneCode.trim());
            return sceneNum + "-" + groupIndex;
        } catch (NumberFormatException e) {
            return sceneCode + "-" + groupIndex;
        }
    }

    private static final class NormalizedText {
        private final String text;
        private final int[] rawStart;
        private final int[] rawEnd;

        private NormalizedText(String text, int[] rawStart, int[] rawEnd) {
            this.text = text;
            this.rawStart = rawStart;
            this.rawEnd = rawEnd;
        }
    }

    private static NormalizedText buildNormalizedText(String raw) {
        if (StrUtil.isEmpty(raw)) {
            return new NormalizedText("", new int[0], new int[0]);
        }
        StringBuilder sb = new StringBuilder(raw.length());
        List<Integer> startList = new ArrayList<>(raw.length());
        List<Integer> endList = new ArrayList<>(raw.length());
        int i = 0;
        while (i < raw.length()) {
            int codePoint = raw.codePointAt(i);
            int next = i + Character.charCount(codePoint);
            String normalized = canonicalizeCodePoint(codePoint);
            for (int k = 0; k < normalized.length(); k++) {
                sb.append(normalized.charAt(k));
                startList.add(i);
                endList.add(next);
            }
            i = next;
        }
        int[] rawStart = new int[startList.size()];
        int[] rawEnd = new int[endList.size()];
        for (int k = 0; k < rawStart.length; k++) {
            rawStart[k] = startList.get(k);
            rawEnd[k] = endList.get(k);
        }
        return new NormalizedText(sb.toString(), rawStart, rawEnd);
    }

    private static String canonicalize(String text) {
        if (StrUtil.isBlank(text)) {
            return "";
        }
        StringBuilder sb = new StringBuilder(text.length());
        int i = 0;
        while (i < text.length()) {
            int codePoint = text.codePointAt(i);
            sb.append(canonicalizeCodePoint(codePoint));
            i += Character.charCount(codePoint);
        }
        return sb.toString();
    }

    private static String canonicalizeCodePoint(int codePoint) {
        if (isInvisibleChar(codePoint) || isWhitespaceChar(codePoint)) {
            return "";
        }
        String nfkc = Normalizer.normalize(new String(Character.toChars(codePoint)), Normalizer.Form.NFKC);
        StringBuilder out = new StringBuilder(nfkc.length());
        for (int k = 0; k < nfkc.length(); k++) {
            char c = nfkc.charAt(k);
            if (isInvisibleChar(c) || isWhitespaceChar(c)) {
                continue;
            }
            Character folded = PUNCT_FOLD_MAP.get(c);
            out.append(folded == null ? c : folded.charValue());
        }
        return out.toString();
    }

    private static boolean isInvisibleChar(int codePoint) {
        return codePoint == 0x200B
                || codePoint == 0x200C
                || codePoint == 0x200D
                || codePoint == 0x2060
                || codePoint == 0xFEFF;
    }

    private static boolean isWhitespaceChar(int codePoint) {
        return Character.isWhitespace(codePoint) || codePoint == 0x00A0;
    }

    private static Map<Character, Character> buildPunctFoldMap() {
        Map<Character, Character> map = new HashMap<>();
        for (char c : "【〖〔〘〚".toCharArray()) {
            map.put(c, '[');
        }
        for (char c : "】〗〕〙〛".toCharArray()) {
            map.put(c, ']');
        }
        for (char c : "「」『』\u201C\u201D\u201E\u201F".toCharArray()) {
            map.put(c, '"');
        }
        for (char c : "\u2018\u2019\u201A\u201B".toCharArray()) {
            map.put(c, '\'');
        }
        map.put('《', '<');
        map.put('〈', '<');
        map.put('》', '>');
        map.put('〉', '>');
        for (char c : "\u2014\u2013\u2015\u2010\u2011\u2012\u2212\u2500\u2501".toCharArray()) {
            map.put(c, '-');
        }
        for (char c : "\u30FB\u2022\u2219\u22C5".toCharArray()) {
            map.put(c, '·');
        }
        map.put('。', '.');
        map.put('、', ',');
        map.put('\u301C', '~');
        return map;
    }

    private static String normalizeWhitespace(String text) {
        if (StrUtil.isBlank(text)) {
            return "";
        }
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFKC);
        normalized = normalized.replaceAll("[\\u200B\\u200C\\u200D\\u2060\\uFEFF]", "");
        return normalized.replaceAll("[\\s\\u00A0]+", "");
    }

    private static Set<String> parseStringSet(String json) {
        Set<String> result = new HashSet<>();
        if (StrUtil.isBlank(json)) {
            return result;
        }
        try {
            List<String> parsed = OBJECT_MAPPER.readValue(
                    json, OBJECT_MAPPER.getTypeFactory().constructCollectionType(List.class, String.class));
            if (CollectionUtil.isNotEmpty(parsed)) {
                for (String s : parsed) {
                    if (StrUtil.isNotBlank(s)) {
                        result.add(s.trim());
                    }
                }
            }
        } catch (Exception ignore) {
        }
        return result;
    }

    private static List<String> parseStringList(String json) {
        if (StrUtil.isBlank(json)) {
            return new ArrayList<>();
        }
        try {
            List<String> parsed = OBJECT_MAPPER.readValue(
                    json, OBJECT_MAPPER.getTypeFactory().constructCollectionType(List.class, String.class));
            return CollectionUtil.isNotEmpty(parsed) ? parsed : new ArrayList<>();
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private String textOrDefault(JsonNode node, String field, String defaultValue) {
        JsonNode child = node.get(field);
        if (child == null || child.isNull()) {
            return defaultValue;
        }
        String text = child.asText();
        return StrUtil.isBlank(text) ? defaultValue : text;
    }

    private Integer intOrDefault(JsonNode node, String field, Integer defaultValue) {
        JsonNode child = node.get(field);
        if (child == null || child.isNull()) {
            return defaultValue;
        }
        if (child.isNumber()) {
            return child.asInt();
        }
        try {
            return Integer.parseInt(child.asText().trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private List<String> fieldNames(JsonNode node) {
        List<String> fields = new ArrayList<>();
        if (node != null && node.isObject()) {
            node.fieldNames().forEachRemaining(fields::add);
        }
        return fields;
    }

    private String serializeArray(JsonNode node, String field) {
        JsonNode child = node.get(field);
        if (child == null || child.isNull() || !child.isArray() || child.isEmpty()) {
            return null;
        }
        try {
            return OBJECT_MAPPER.writeValueAsString(child);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.helper.storyboard_shot_group_plan_parser.22", field));
            return child.toString();
        }
    }
}
