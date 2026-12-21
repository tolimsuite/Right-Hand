package cn.tolim.righthand.application.core.rps.helper;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.rps.helper.StoryboardScriptCoveragePlanner.CoverageBatch;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class StoryboardSceneEnvelopeParser {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    public List<SceneEnvelope> parse(String llmOutput, List<RightHandRolePropScene> sceneAssets, boolean writerOutput) {
        return parseStructure(llmOutput, sceneAssets, writerOutput, false);
    }

    private List<SceneEnvelope> parseStructure(
            String llmOutput,
            List<RightHandRolePropScene> sceneAssets,
            boolean writerOutput,
            boolean allowEmptyScenes) {
        if (StrUtil.isBlank(llmOutput) || CollectionUtil.isEmpty(sceneAssets)) {
            log.error(Messages.get(
                    "log.application_core.rps.helper.storyboard_scene_envelope_parser.1",
                    StrUtil.isBlank(llmOutput),
                    CollectionUtil.isEmpty(sceneAssets) ? 0 : sceneAssets.size()));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.helper.storyboard_scene_envelope_parser.1"));
        }

        Map<String, RightHandRolePropScene> sceneIndex = buildSceneIndex(sceneAssets);
        JsonNode root = readRootObject(llmOutput);
        if (root.size() != 1
                || !root.has("scenes")
                || !root.get("scenes").isArray()
                || (!allowEmptyScenes && root.get("scenes").isEmpty())) {
            log.error(Messages.get(
                    "log.application_core.rps.helper.storyboard_scene_envelope_parser.2", root.fieldNames()));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.helper.storyboard_scene_envelope_parser.2"));
        }

        List<SceneEnvelope> result = new ArrayList<>();
        for (JsonNode sceneNode : root.get("scenes")) {
            if (!sceneNode.isObject()
                    || sceneNode.size() != 2
                    || !sceneNode.has("sceneName")
                    || !sceneNode.has("shots")) {
                log.error(Messages.get(
                        "log.application_core.rps.helper.storyboard_scene_envelope_parser.3", sceneNode.fieldNames()));
                throw new ServiceException(
                        Messages.get("error.application_core.rps.helper.storyboard_scene_envelope_parser.2"));
            }
            String sceneName = StrUtil.trim(sceneNode.path("sceneName").asText(""));
            RightHandRolePropScene scene = sceneIndex.get(normalizeSceneName(sceneName));
            if (Objects.isNull(scene)) {
                log.error(
                        Messages.get("log.application_core.rps.helper.storyboard_scene_envelope_parser.4", sceneName));
                throw new ServiceException(
                        Messages.get("error.application_core.rps.helper.storyboard_scene_envelope_parser.3"));
            }
            JsonNode shotsNode = sceneNode.get("shots");
            if (Objects.isNull(shotsNode) || !shotsNode.isArray() || shotsNode.isEmpty()) {
                log.error(
                        Messages.get("log.application_core.rps.helper.storyboard_scene_envelope_parser.5", sceneName));
                throw new ServiceException(
                        Messages.get("error.application_core.rps.helper.storyboard_scene_envelope_parser.2"));
            }

            List<JsonNode> shots = new ArrayList<>();
            List<String> plotParts = new ArrayList<>();
            for (JsonNode shotNode : shotsNode) {
                if (!shotNode.isObject()) {
                    log.error(Messages.get(
                            "log.application_core.rps.helper.storyboard_scene_envelope_parser.6", sceneName));
                    throw new ServiceException(
                            Messages.get("error.application_core.rps.helper.storyboard_scene_envelope_parser.2"));
                }
                Map<String, String> writerFields = Map.of();
                if (writerOutput) {
                    shotNode = StoryboardWriterContentParser.normalizeShot(shotNode);
                    writerFields = StoryboardWriterContentParser.parse(shotNode.get("content"));
                    if (shotNode.size() != 1
                            || writerFields.size()
                                    != StoryboardWriterContentParser.requiredFields()
                                            .size()) {
                        log.error(Messages.get(
                                "log.application_core.rps.helper.storyboard_scene_envelope_parser.7",
                                sceneName,
                                shotNode.fieldNames()));
                        throw new ServiceException(
                                Messages.get("error.application_core.rps.helper.storyboard_scene_envelope_parser.2"));
                    }
                }
                shots.add(shotNode);
                String plotPart = writerOutput
                        ? writerFields.getOrDefault("剧本内容", "")
                        : StrUtil.trim(shotNode.path("scriptContent").asText(""));
                if (StrUtil.isNotBlank(plotPart)) {
                    plotParts.add(plotPart);
                }
            }
            if (plotParts.isEmpty()) {
                log.error(
                        Messages.get("log.application_core.rps.helper.storyboard_scene_envelope_parser.8", sceneName));
                throw new ServiceException(
                        Messages.get("error.application_core.rps.helper.storyboard_scene_envelope_parser.4"));
            }
            String plotContent = String.join("\n", plotParts);
            if (!allowEmptyScenes
                    && !result.isEmpty()
                    && Objects.equals(result.get(result.size() - 1).scene().getId(), scene.getId())) {
                SceneEnvelope previous = result.remove(result.size() - 1);
                List<JsonNode> mergedShots = new ArrayList<>(previous.shots());
                mergedShots.addAll(shots);
                result.add(new SceneEnvelope(
                        previous.scene(),
                        previous.sceneName(),
                        mergedShots,
                        previous.plotContent() + "\n" + plotContent));
            } else {
                result.add(new SceneEnvelope(scene, sceneName, shots, plotContent));
            }
        }
        return result;
    }

    public List<SceneEnvelope> parse(
            String llmOutput, List<RightHandRolePropScene> sceneAssets, boolean writerOutput, String expectedScript) {
        return parse(llmOutput, sceneAssets, writerOutput, expectedScript, false);
    }

    public List<SceneEnvelope> parse(
            String llmOutput,
            List<RightHandRolePropScene> sceneAssets,
            boolean writerOutput,
            String expectedScript,
            boolean allowPartialCoverage) {
        CoverageBatch legacyBatch =
                new CoverageBatch(0, expectedScript, "", List.of(), List.of(), StrUtil.length(expectedScript));
        return parse(llmOutput, sceneAssets, writerOutput, legacyBatch, allowPartialCoverage);
    }

    public List<SceneEnvelope> parse(
            String llmOutput,
            List<RightHandRolePropScene> sceneAssets,
            boolean writerOutput,
            CoverageBatch expectedBatch,
            boolean allowPartialCoverage) {
        List<SceneEnvelope> result = parseStructure(llmOutput, sceneAssets, writerOutput, allowPartialCoverage);
        if (allowPartialCoverage && result.isEmpty()) {
            return result;
        }
        StoryboardVisualDirectiveValidator.validate(result, expectedBatch, writerOutput, allowPartialCoverage);
        return result;
    }

    private Map<String, RightHandRolePropScene> buildSceneIndex(List<RightHandRolePropScene> sceneAssets) {
        Map<String, RightHandRolePropScene> result = new LinkedHashMap<>();
        for (RightHandRolePropScene scene : sceneAssets) {
            if (Objects.isNull(scene) || Objects.isNull(scene.getId()) || StrUtil.isBlank(scene.getName())) {
                continue;
            }
            String key = normalizeSceneName(scene.getName());
            RightHandRolePropScene previous = result.putIfAbsent(key, scene);
            if (Objects.nonNull(previous) && !Objects.equals(previous.getId(), scene.getId())) {
                log.error(Messages.get(
                        "log.application_core.rps.helper.storyboard_scene_envelope_parser.9",
                        previous.getId(),
                        scene.getId(),
                        scene.getName()));
                throw new ServiceException(
                        Messages.get("error.application_core.rps.helper.storyboard_scene_envelope_parser.5"));
            }
        }
        return result;
    }

    private JsonNode readRootObject(String llmOutput) {
        String text = stripCodeFence(llmOutput);
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start < 0 || end < start) {
            log.error(Messages.get("log.application_core.rps.helper.storyboard_scene_envelope_parser.10"));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.helper.storyboard_scene_envelope_parser.2"));
        }
        try {
            String rootText = text.substring(start, end + 1);
            JsonNode root = OBJECT_MAPPER.readTree(rootText);
            if (!root.isObject()) {
                throw new ServiceException(
                        Messages.get("error.application_core.rps.helper.storyboard_scene_envelope_parser.2"));
            }
            return root;
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.rps.helper.storyboard_scene_envelope_parser.11"), e);
            throw new ServiceException(
                    Messages.get("error.application_core.rps.helper.storyboard_scene_envelope_parser.2"));
        }
    }

    private String stripCodeFence(String value) {
        String text = StrUtil.trim(value);
        if (!text.startsWith("```")) {
            return text;
        }
        int firstBreak = text.indexOf('\n');
        int closing = text.lastIndexOf("```");
        if (firstBreak >= 0 && closing > firstBreak) {
            return text.substring(firstBreak + 1, closing).trim();
        }
        return text;
    }

    private String normalizeSceneName(String value) {
        if (StrUtil.isBlank(value)) {
            return "";
        }
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFKC).trim();
        return normalized.replaceAll("\\s+", "");
    }

    public record SceneEnvelope(
            RightHandRolePropScene scene, String sceneName, List<JsonNode> shots, String plotContent) {}
}
