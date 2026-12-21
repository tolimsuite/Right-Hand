package cn.tolim.righthand.application.core.rps.helper;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.domain.RightHandScenePlot;
import cn.tolim.righthand.application.core.rps.helper.StoryboardScriptCoveragePlanner.CoverageBatch;
import cn.tolim.righthand.application.core.rps.helper.StoryboardScriptCoveragePlanner.StructureCue;
import cn.tolim.righthand.application.core.rps.helper.StoryboardScriptCoveragePlanner.VisualDirective;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class StoryboardScriptBatchPlanner {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final String MERGE_SEPARATOR = "\n\n";

    public List<BatchPlanItem> planBatches(
            List<RightHandScenePlot> plots, Map<Long, RightHandRolePropScene> sceneIndex) {
        List<BatchPlanItem> result = new ArrayList<>();
        if (CollectionUtil.isEmpty(plots)) {
            log.info(Messages.get("log.application_core.rps.helper.storyboard_script_batch_planner.1"));
            return result;
        }

        int globalIndex = 0;
        for (RightHandScenePlot p : plots) {
            if (Objects.isNull(p)) {
                continue;
            }
            BatchPlanItem item = newBatch(p, sceneIndex);
            item.appendPlot(p);
            item.setBatchIndex(globalIndex);
            item.setShotCodes(new ArrayList<>(item.getSceneCodes()));
            result.add(item);
            globalIndex++;
        }

        log.info(Messages.get(
                "log.application_core.rps.helper.storyboard_script_batch_planner.2", plots.size(), result.size()));
        return result;
    }

    public List<BatchPlanItem> planScriptChunks(List<String> scriptChunks) {
        List<BatchPlanItem> result = new ArrayList<>();
        List<String> canonicalChunks = canonicalizeScriptChunks(scriptChunks);
        if (canonicalChunks.isEmpty()) {
            return result;
        }
        for (int i = 0; i < canonicalChunks.size(); i++) {
            String chunk = canonicalChunks.get(i);
            BatchPlanItem item = new BatchPlanItem();
            item.setBatchIndex(i);
            item.setCharCount(chunk.length());
            item.setMergedPlotContent(chunk);
            result.add(item);
        }
        return result;
    }

    public List<BatchPlanItem> planCoverageBatches(List<CoverageBatch> coverageBatches) {
        List<BatchPlanItem> result = new ArrayList<>();
        if (CollectionUtil.isEmpty(coverageBatches)) {
            return result;
        }
        for (CoverageBatch coverageBatch : coverageBatches) {
            if (Objects.isNull(coverageBatch) || StrUtil.isBlank(coverageBatch.narrativeText())) {
                continue;
            }
            BatchPlanItem item = new BatchPlanItem();
            item.setBatchIndex(coverageBatch.batchIndex());
            item.setCharCount(coverageBatch.charCount());
            item.setMergedPlotContent(coverageBatch.narrativeText());
            item.setReferenceContext(coverageBatch.referenceContext());
            item.setStructureCues(new ArrayList<>(coverageBatch.structureCues()));
            item.setVisualDirectives(new ArrayList<>(coverageBatch.directives()));
            result.add(item);
        }
        return result;
    }

    public List<String> canonicalizeScriptChunks(List<String> scriptChunks) {
        if (CollectionUtil.isEmpty(scriptChunks)) {
            return new ArrayList<>();
        }
        return scriptChunks.stream().filter(StrUtil::isNotBlank).collect(Collectors.toCollection(ArrayList::new));
    }

    private BatchPlanItem newBatch(RightHandScenePlot p, Map<Long, RightHandRolePropScene> sceneIndex) {
        BatchPlanItem item = new BatchPlanItem();
        item.setSceneId(p.getSceneId());
        RightHandRolePropScene scene = (sceneIndex == null) ? null : sceneIndex.get(p.getSceneId());
        if (Objects.nonNull(scene)) {
            item.setSceneName(scene.getName());
        }
        return item;
    }

    private static List<String> parseJsonArrayOrFallback(String raw) {
        if (StrUtil.isBlank(raw)) {
            return new ArrayList<>();
        }
        String trimmed = raw.trim();
        if (trimmed.startsWith("[")) {
            try {
                List<String> parsed = OBJECT_MAPPER.readValue(trimmed, new TypeReference<List<String>>() {});
                if (CollectionUtil.isNotEmpty(parsed)) {
                    return parsed;
                }
            } catch (Exception ignore) {
            }
        }
        List<String> fallback = new ArrayList<>(1);
        fallback.add(trimmed);
        return fallback;
    }

    @Data
    public static class BatchPlanItem {
        private Long sceneId;

        private String sceneName;

        private Integer batchIndex;

        private List<Long> plotIds = new ArrayList<>();

        private List<String> sceneCodes = new ArrayList<>();

        private List<String> shotCodes = new ArrayList<>();

        private int charCount;

        private String mergedPlotContent;

        private String referenceContext;

        private List<StructureCue> structureCues = new ArrayList<>();

        private List<VisualDirective> visualDirectives = new ArrayList<>();

        private List<String> mergedCharacters = new ArrayList<>();

        private String mergedCharacterActions;

        private String mergedCharacterStates;

        private List<String> mergedKeyDialogues = new ArrayList<>();

        private String mergedSceneFunction;

        private String mergedTimeOfDay;

        private String mergedEraCoordinate;

        private String mergedDateCoordinate;

        private String mergedWeather;

        private Long shotGroupPlanId;

        private String sourceSceneCode;

        private String groupCode;

        private Integer groupIndex;

        private String groupPreviousSummary;

        private String groupNextSummary;

        public void appendPlot(RightHandScenePlot p) {
            if (Objects.isNull(p)) {
                return;
            }
            plotIds.add(p.getId());
            sceneCodes.add(StrUtil.nullToEmpty(p.getSceneCode()));
            charCount += StrUtil.length(p.getPlotContent());

            mergedPlotContent = joinWithNewline(mergedPlotContent, p.getPlotContent());
            mergedCharacterActions = joinWithNewline(mergedCharacterActions, p.getCharacterActions());
            mergedCharacterStates = joinWithNewline(mergedCharacterStates, p.getCharacterStates());
            mergedSceneFunction = joinWithNewline(mergedSceneFunction, p.getSceneFunction());

            mergeUniqueInto(mergedCharacters, parseJsonArrayOrFallback(p.getCharacters()));
            mergeUniqueInto(mergedKeyDialogues, parseJsonArrayOrFallback(p.getKeyDialogues()));

            mergedTimeOfDay = firstNonBlank(mergedTimeOfDay, p.getTimeOfDay());
            mergedEraCoordinate = firstNonBlank(mergedEraCoordinate, p.getEraCoordinate());
            mergedDateCoordinate = firstNonBlank(mergedDateCoordinate, p.getDateCoordinate());
            mergedWeather = firstNonBlank(mergedWeather, p.getWeather());
        }

        private static String joinWithNewline(String oldVal, String add) {
            if (StrUtil.isBlank(add)) {
                return oldVal;
            }
            if (StrUtil.isBlank(oldVal)) {
                return add;
            }
            return oldVal + MERGE_SEPARATOR + add;
        }

        private static String firstNonBlank(String oldVal, String add) {
            if (StrUtil.isNotBlank(oldVal)) {
                return oldVal;
            }
            return StrUtil.isBlank(add) ? null : add;
        }

        private static void mergeUniqueInto(List<String> target, List<String> add) {
            if (CollectionUtil.isEmpty(add)) {
                return;
            }
            for (String item : add) {
                if (StrUtil.isBlank(item)) {
                    continue;
                }
                String trimmed = item.trim();
                if (!target.contains(trimmed)) {
                    target.add(trimmed);
                }
            }
        }
    }
}
