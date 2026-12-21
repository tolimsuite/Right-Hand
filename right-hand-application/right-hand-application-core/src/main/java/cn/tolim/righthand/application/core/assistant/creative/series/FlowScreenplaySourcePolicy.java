package cn.tolim.righthand.application.core.assistant.creative.series;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.assistant.artifact.mapper.RightHandRuntimeSourceChunkMapper;
import cn.tolim.righthand.application.core.assistant.creative.source.ScriptCreativeSourceProvider;
import cn.tolim.righthand.application.core.assistant.domain.RightHandAssistantSession;
import cn.tolim.righthand.application.core.assistant.error.AssistantServiceException;
import cn.tolim.righthand.application.core.assistant.scope.ResolvedContextRef;
import cn.tolim.righthand.application.core.assistant.service.AssistantEntryTransport;
import cn.tolim.righthand.application.core.assistant.source.service.AssistantDocumentAccess;
import cn.tolim.righthand.application.core.script.helper.ScriptEpisodeSplitter;
import cn.tolim.righthand.application.core.script.helper.UserScriptContentHash;
import cn.tolim.righthand.application.core.script.service.IUserScriptBusinessService;
import cn.tolim.righthand.application.core.script.service.ScriptLimitsService;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class FlowScreenplaySourcePolicy {
    public static final String CONTRACT = "flow-screenplay/v1";
    public static final String PIN = "_flowScreenplay";
    public static final String REALTIME_PATH = API_PATH + "/ws/canvas/assistant";
    private static final int MAX_IMPORTED_CODE_UNITS = 120_000;
    private final ScriptLimitsService limits;
    private final AssistantDocumentAccess documents;
    private final RightHandRuntimeSourceChunkMapper chunks;
    private final IUserScriptBusinessService scripts;

    public static boolean applies(RightHandAssistantSession session) {
        return session != null
                && supportsEntry(session.getModuleCode(), AssistantEntryTransport.of(session))
                && "ADAPT".equals(session.getMode())
                && session.getProjectId() != null
                && session.getProjectId() > 0
                && session.getEpisodeId() != null
                && session.getEpisodeId() >= 0;
    }

    public static boolean supportsEntry(String moduleCode, String transport) {
        return "SCREENWRITER".equals(moduleCode) && "MAIN".equals(transport);
    }

    public void validateReferences(
            Long userId, RightHandAssistantSession session, List<ResolvedContextRef> references) {
        if (!applies(session)) return;
        int total = 0;
        for (ResolvedContextRef resolved : references) {
            if (!"DOCUMENT".equals(resolved.contextRef().getKind())) continue;
            total += readDocument(userId, session, resolved).length();
            if (total > MAX_IMPORTED_CODE_UNITS)
                throw invalid(
                        "FLOW_SCRIPT_SOURCE_TOO_LARGE",
                        Messages.get(
                                "error.application_core.assistant.creative.series.flow_screenplay_source_policy.3"));
        }
    }

    public JSONObject pin(Long userId, RightHandAssistantSession session, List<ResolvedContextRef> references) {
        var script = scripts.selectUserScriptByProject(session.getProjectId(), session.getEpisodeId(), userId);
        int limit = episodeLimit(session);
        if (script != null && ScriptLimitsService.countChars(script.getOriginalText()) > limit) {
            throw invalid(
                    "FLOW_SCRIPT_EPISODE_TOO_LONG",
                    Messages.get(
                            "error.application_core.assistant.creative.series.flow_screenplay_source_policy.4", limit));
        }
        JSONObject pin = JSONObject.of("version", CONTRACT, "baseline", revision(script), "limit", limit);
        var selections = references.stream()
                .filter(ref -> "SCRIPT".equals(ref.contextRef().getKind())
                        && ref.contextRef().getSelection() != null)
                .toList();
        if (selections.size() == 1 && script != null) {
            var selection = selections.get(0).contextRef().getSelection();
            String source = script.getOriginalText();
            if (source != null
                    && selection.getStart() >= 0
                    && selection.getStart() <= selection.getEnd()
                    && selection.getEnd() <= source.length()
                    && SecureUtil.sha256(source.substring(selection.getStart(), selection.getEnd()))
                            .equals(selection.getSelectedTextHash())) {
                pin.put("selection", JSONObject.of("start", selection.getStart(), "end", selection.getEnd()));
                pin.put(
                        "outsideCount",
                        ScriptLimitsService.countChars(source.substring(0, selection.getStart()))
                                + ScriptLimitsService.countChars(source.substring(selection.getEnd())));
            }
        }
        return pin;
    }

    public static String revision(cn.tolim.righthand.application.core.platform.domain.RightHandComicScript script) {
        if (script == null) return "script:0:v0:" + UserScriptContentHash.calculate("");
        return ScriptCreativeSourceProvider.revision(script, UserScriptContentHash.calculate(script.getOriginalText()));
    }

    public JSONObject modelInput(
            Long userId, RightHandAssistantSession session, JSONObject pin, List<ResolvedContextRef> references) {
        var script = scripts.selectUserScriptByProject(session.getProjectId(), session.getEpisodeId(), userId);
        if (!revision(script).equals(pin.getString("baseline"))) {
            throw new AssistantServiceException(
                    409,
                    "FLOW_SCRIPT_BASELINE_CHANGED",
                    Messages.get("error.application_core.assistant.creative.series.flow_screenplay_source_policy.1"),
                    null);
        }
        String current = script == null ? "" : java.util.Objects.toString(script.getOriginalText(), "");
        JSONArray sources = new JSONArray();
        JSONArray selections = new JSONArray();
        for (ResolvedContextRef resolved : references) {
            var ref = resolved.contextRef();
            if ("DOCUMENT".equals(ref.getKind())) {
                sources.add(JSONObject.of(
                        "source", "SINGLE_EPISODE_DOCUMENT", "text", readDocument(userId, session, resolved)));
            } else if ("SCRIPT".equals(ref.getKind()) && ref.getSelection() != null) {
                var selection = ref.getSelection();
                if (selection.getStart() < 0
                        || selection.getStart() > selection.getEnd()
                        || selection.getEnd() > current.length()) throw incomplete();
                String selected = current.substring(selection.getStart(), selection.getEnd());
                if (!SecureUtil.sha256(selected).equals(selection.getSelectedTextHash())) throw incomplete();
                selections.add(
                        JSONObject.of("start", selection.getStart(), "end", selection.getEnd(), "text", selected));
            }
        }
        return JSONObject.of(
                "contract",
                CONTRACT,
                "currentScript",
                current,
                "selections",
                selections,
                "documents",
                sources,
                "maxEpisodeCharacters",
                episodeLimit(session));
    }

    private String readDocument(Long userId, RightHandAssistantSession session, ResolvedContextRef resolved) {
        var snapshot = documents.require(userId, resolved.contextRef().getDocumentId());
        var revision = snapshot.revision();
        if (revision.getCharCount() == null
                || revision.getCharCount() > MAX_IMPORTED_CODE_UNITS
                || revision.getChunkCount() == null
                || revision.getChunkCount() < 1
                || revision.getChunkCount() > 100) {
            throw invalid(
                    "FLOW_SCRIPT_SOURCE_TOO_LARGE",
                    Messages.get("error.application_core.assistant.creative.series.flow_screenplay_source_policy.5"));
        }
        var parts = chunks.selectAuthorizedPage(userId, revision.getId(), -1, 100);
        if (parts.size() != revision.getChunkCount()) throw incomplete();
        StringBuilder source = new StringBuilder(revision.getCharCount());
        for (var part : parts) {
            if (part.getContentText() == null
                    || part.getCharStart() == null
                    || part.getCharStart() != source.length()
                    || part.getContentText().length() > MAX_IMPORTED_CODE_UNITS - source.length()) {
                throw incomplete();
            }
            source.append(part.getContentText());
        }
        String text = source.toString();
        if (text.length() != revision.getCharCount() || !SecureUtil.sha256(text).equals(revision.getContentHash())) {
            throw incomplete();
        }
        validateDocument(session, text);
        return text;
    }

    public void validateDocument(RightHandAssistantSession session, String text) {
        int limit = episodeLimit(session);
        if (text.length() > MAX_IMPORTED_CODE_UNITS) {
            throw invalid(
                    "FLOW_SCRIPT_SOURCE_TOO_LARGE",
                    Messages.get("error.application_core.assistant.creative.series.flow_screenplay_source_policy.5"));
        }
        var episodes = ScriptEpisodeSplitter.split(text, "第一集");
        var chapters = ScriptEpisodeSplitter.split(text, "第一话");
        if (episodes.size() + chapters.size() > 1) {
            throw invalid(
                    "FLOW_SCRIPT_MULTIPLE_EPISODES",
                    Messages.get("error.application_core.assistant.creative.series.flow_screenplay_source_policy.6"));
        }
        if (episodes.isEmpty()) episodes = chapters;
        int count = ScriptLimitsService.countChars(text);
        if (count > limit) {
            throw new AssistantServiceException(
                    422,
                    "FLOW_SCRIPT_EPISODE_TOO_LONG",
                    Messages.get("error.application_core.assistant.creative.series.flow_screenplay_source_policy.2"),
                    Map.of("count", count, "limit", limit));
        }
        if (count == 0 || !episodes.isEmpty() && !episodes.get(0).isBodyPresent()) {
            throw invalid(
                    "FLOW_SCRIPT_SOURCE_EMPTY",
                    Messages.get("error.application_core.assistant.creative.series.flow_screenplay_source_policy.7"));
        }
    }

    public int episodeLimit(RightHandAssistantSession session) {
        return Math.min(
                10_000,
                session.getEpisodeId() == 0
                        ? ScriptLimitsService.MOVIE_MAX_CHARS
                        : limits.current().episodeMaxChars());
    }

    private AssistantServiceException incomplete() {
        return invalid(
                "FLOW_SCRIPT_SOURCE_INCOMPLETE",
                Messages.get("error.application_core.assistant.creative.series.flow_screenplay_source_policy.8"));
    }

    private AssistantServiceException invalid(String code, String message) {
        return new AssistantServiceException(422, code, message, null);
    }
}
