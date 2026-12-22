package cn.tolim.righthand.application.core.rps.helper;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.agent.IRightHandAgentService;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaTaskResponse;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.TextOutputLimitResolver;
import cn.tolim.righthand.application.core.media.provider.TextReasoningOptionsResolver;
import cn.tolim.righthand.application.core.media.service.IMediaGenerationService;
import cn.tolim.righthand.application.core.platform.domain.RightHandAgent;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicScript;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicEpisodeService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicScriptService;
import cn.tolim.righthand.application.core.platform.service.IRightHandMediaTaskService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneService;
import cn.tolim.righthand.application.core.rps.model.ExistingAssetLib;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService.TextCallBillingContext;
import cn.tolim.righthand.application.core.rps.service.impl.TextTaskExecutionRejectedException;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.communal.config.RightHandAppConfig;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class AssetExtractHelper {
    private static final String DEL_FLAG_NORMAL = "0";
    private static final String LLM_STATUS_SUCCEEDED = "SUCCEEDED";
    private static final int SCRIPT_STATUS_ACTIVE = 1;
    private static final int IS_EXTRACTED_YES = 1;

    private static final String PROMPT_LIB_DIR = "lib/prompts";

    private static final int AGENT_STATUS_ENABLED = 1;

    private static final String PROMPT_CACHE_TEMP_SUFFIX = ".tmp";

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final String BIZ_TASK_TYPE_EXTRACT = "extract";
    private static final String CALL_INPUT_SHA_MARKER = ",inputSha=";
    private static final long REPLAY_CACHE_TTL_MILLIS = 5L * 60L * 1000L;
    private static final int REPLAY_CACHE_MAX_ENTRIES = 16;
    private static final long REPLAY_CACHE_MAX_TEXT_CHARS = 16L * 1024L * 1024L;
    private static final int WRITER_OUTPUT_TOKENS_PER_SOURCE_CHAR = 8;
    private static final int STANDARD_OUTPUT_TOKENS_PER_SOURCE_CHAR = 4;

    @org.springframework.beans.factory.annotation.Value("${right-hand.extract.llm-poll.timeout-seconds:600}")
    private long llmPollTimeoutSeconds;

    @org.springframework.beans.factory.annotation.Value("${right-hand.extract.llm-poll.interval-seconds:3}")
    private long llmPollIntervalSeconds;

    @org.springframework.beans.factory.annotation.Value("${right-hand.extract.llm.max-tokens:65536}")
    private int llmMaxTokens;

    @org.springframework.beans.factory.annotation.Value("${right-hand.extract.llm.structured-max-tokens:8192}")
    private int llmStructuredMaxTokens;

    @org.springframework.beans.factory.annotation.Value("${right-hand.extract.llm.storyboard-script-min-tokens:16384}")
    private int storyboardScriptMinTokens;

    @org.springframework.beans.factory.annotation.Value("${right-hand.extract.llm.storyboard-script-max-tokens:49152}")
    private int storyboardScriptMaxTokens;

    private static final Pattern PROP_SUFFIX_PATTERN =
            Pattern.compile("[（(]参考[^）)]*[）)]|\\[注[^\\]]*\\]|，仅供参考|。仅供参考$|（[^）]*视觉[^）]*）", Pattern.CASE_INSENSITIVE);

    @Autowired
    private IRightHandComicScriptService scriptService;

    @Autowired
    private IRightHandComicEpisodeService episodeService;

    @Autowired
    private IRightHandRolePropSceneService rpsService;

    @Autowired
    private IRightHandAgentService rightHandAgentService;

    @Autowired
    private IMediaGenerationService mediaGenerationService;

    @Autowired
    private IRightHandMediaTaskService mediaTaskService;

    @Autowired
    private IExtractBillingService extractBillingService;

    @Autowired
    private IAiModelConfigService aiModelConfigService;

    @Autowired
    private cn.tolim.righthand.application.core.model.definition.ModelInvocationResolver modelInvocationResolver;

    private final ConcurrentHashMap<String, CachedFlag> supportsSystemPromptCache = new ConcurrentHashMap<>();
    private final Object successfulReplayCacheLock = new Object();
    private final LinkedHashMap<ReplayCacheKey, CachedReplayResults> successfulReplayCache =
            new LinkedHashMap<>(16, 0.75F, true);
    private long successfulReplayCacheTextChars;

    private static final long SUPPORTS_SYSTEM_CACHE_TTL_MS = 5 * 60 * 1000L;

    private static final class CachedFlag {
        final boolean value;
        final long expireAt;

        CachedFlag(boolean value, long expireAt) {
            this.value = value;
            this.expireAt = expireAt;
        }
    }

    public String loadScriptContent(Long projectId, Long episodeId, Long userId) {
        LambdaQueryWrapper<RightHandComicScript> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandComicScript::getProjectId, projectId);
        wrapper.eq(RightHandComicScript::getEpisodeId, episodeId);
        wrapper.eq(RightHandComicScript::getUserId, userId);
        wrapper.eq(RightHandComicScript::getStatus, SCRIPT_STATUS_ACTIVE);
        wrapper.eq(RightHandComicScript::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.select(RightHandComicScript::getOriginalText);
        wrapper.orderByDesc(RightHandComicScript::getUpdateTime);
        wrapper.orderByDesc(RightHandComicScript::getId);
        wrapper.last("LIMIT 1");
        RightHandComicScript script =
                scriptService.list(wrapper).stream().findFirst().orElse(null);
        if (Objects.isNull(script)) {
            return null;
        }
        return script.getOriginalText();
    }

    public String loadAllScriptsContent(Long projectId, Long userId) {
        LambdaQueryWrapper<RightHandComicScript> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandComicScript::getProjectId, projectId);
        wrapper.eq(RightHandComicScript::getUserId, userId);
        wrapper.eq(RightHandComicScript::getStatus, SCRIPT_STATUS_ACTIVE);
        wrapper.eq(RightHandComicScript::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.select(RightHandComicScript::getOriginalText);
        wrapper.orderByAsc(RightHandComicScript::getCreateTime);
        List<RightHandComicScript> scripts = scriptService.list(wrapper);

        if (CollectionUtil.isEmpty(scripts)) {
            return null;
        }

        StringBuilder sb = new StringBuilder();
        for (RightHandComicScript script : scripts) {
            String text = script.getOriginalText();
            if (StrUtil.isNotBlank(text)) {
                if (!sb.isEmpty()) {
                    sb.append("\n\n---\n\n");
                }
                sb.append(text);
            }
        }
        return sb.isEmpty() ? null : sb.toString();
    }

    public List<String> loadGroupedScriptsContent(Long projectId, int groupSize, Long userId) {
        LambdaQueryWrapper<RightHandComicEpisode> episodeWrapper = Wrappers.lambdaQuery();
        episodeWrapper.eq(RightHandComicEpisode::getProjectId, projectId);
        episodeWrapper.eq(RightHandComicEpisode::getDelFlag, DEL_FLAG_NORMAL);
        episodeWrapper.orderByAsc(RightHandComicEpisode::getEpisodeNo);
        List<RightHandComicEpisode> episodes = episodeService.list(episodeWrapper);

        if (CollectionUtil.isEmpty(episodes)) {
            return Collections.emptyList();
        }

        List<List<RightHandComicEpisode>> groups = new ArrayList<>();
        for (int i = 0; i < episodes.size(); i += groupSize) {
            int end = Math.min(i + groupSize, episodes.size());
            groups.add(episodes.subList(i, end));
        }

        List<String> groupedScripts = new ArrayList<>();
        for (int i = 0; i < groups.size(); i++) {
            List<RightHandComicEpisode> group = groups.get(i);
            StringBuilder sb = new StringBuilder();
            for (RightHandComicEpisode episode : group) {
                String text = loadScriptContent(projectId, episode.getId(), userId);
                if (StrUtil.isNotBlank(text)) {
                    if (!sb.isEmpty()) {
                        sb.append("\n\n---\n\n");
                    }
                    sb.append("【第").append(episode.getEpisodeNo()).append("集】\n\n");
                    sb.append(text);
                }
            }
            if (!sb.isEmpty()) {
                groupedScripts.add(sb.toString());
            }
        }

        return groupedScripts;
    }

    public int countScriptCharacters(Long projectId, Long episodeId, Long userId) {
        LambdaQueryWrapper<RightHandComicScript> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandComicScript::getProjectId, projectId);
        if (Objects.nonNull(episodeId)) {
            wrapper.eq(RightHandComicScript::getEpisodeId, episodeId);
        }
        wrapper.eq(RightHandComicScript::getUserId, userId);
        wrapper.eq(RightHandComicScript::getStatus, SCRIPT_STATUS_ACTIVE);
        wrapper.eq(RightHandComicScript::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.select(
                RightHandComicScript::getId, RightHandComicScript::getEpisodeId, RightHandComicScript::getOriginalText);
        List<RightHandComicScript> scripts = scriptService.list(wrapper);

        log.info(Messages.get(
                "log.application_core.rps.helper.asset_extract_helper.1", projectId, episodeId, scripts.size()));

        int totalChars = 0;
        for (RightHandComicScript script : scripts) {
            String text = script.getOriginalText();
            int len = StrUtil.isNotBlank(text) ? text.length() : 0;
            if (len > 0) {
                totalChars += len;
                log.info(Messages.get(
                        "log.application_core.rps.helper.asset_extract_helper.2",
                        script.getId(),
                        script.getEpisodeId(),
                        len));
            } else {
                log.warn(Messages.get(
                        "log.application_core.rps.helper.asset_extract_helper.3",
                        script.getId(),
                        script.getEpisodeId()));
            }
        }
        log.info(Messages.get(
                "log.application_core.rps.helper.asset_extract_helper.4", projectId, episodeId, totalChars));
        return totalChars;
    }

    public int countEpisodes(Long projectId) {
        LambdaQueryWrapper<RightHandComicEpisode> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandComicEpisode::getProjectId, projectId);
        wrapper.eq(RightHandComicEpisode::getDelFlag, DEL_FLAG_NORMAL);
        return (int) episodeService.count(wrapper);
    }

    public String loadCharactersLibInfo(Long projectId) {
        if (Objects.isNull(projectId)) {
            return "无";
        }
        LambdaQueryWrapper<RightHandRolePropScene> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandRolePropScene::getName,
                RightHandRolePropScene::getAliasesName,
                RightHandRolePropScene::getIntroduction);
        wrapper.eq(RightHandRolePropScene::getProjectId, projectId);
        wrapper.eq(RightHandRolePropScene::getAssetType, "character");
        wrapper.eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.orderByAsc(RightHandRolePropScene::getId);
        List<RightHandRolePropScene> list = rpsService.list(wrapper);
        if (CollectionUtil.isEmpty(list)) {
            return "无";
        }
        Set<String> seen = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        StringBuilder sb = new StringBuilder();
        for (RightHandRolePropScene asset : list) {
            String name = asset.getName();
            if (StrUtil.isBlank(name) || !seen.add(name)) {
                continue;
            }
            sb.append("- ").append(name);
            String aliasesRaw = StrUtil.blankToDefault(asset.getAliasesName(), "");
            if (StrUtil.isNotBlank(aliasesRaw)) {
                String[] parts = aliasesRaw.split("[,，]");
                List<String> aliasList = new ArrayList<>();
                for (String p : parts) {
                    String t = p.trim();
                    if (StrUtil.isNotBlank(t)) {
                        aliasList.add(t);
                    }
                }
                if (!aliasList.isEmpty()) {
                    sb.append("（别名：").append(String.join("/", aliasList)).append("）");
                }
            }
            String intro = StrUtil.blankToDefault(asset.getIntroduction(), "");
            if (StrUtil.isNotBlank(intro)) {
                String oneLine = intro.replaceAll("\\s+", " ").trim();
                if (oneLine.length() > 200) {
                    oneLine = oneLine.substring(0, 200) + "...";
                }
                sb.append("：").append(oneLine);
            }
            sb.append("\n");
        }
        String text = sb.toString().trim();
        return text.isEmpty() ? "无" : text;
    }

    public int countExistingCharacters(Long projectId) {
        LambdaQueryWrapper<RightHandRolePropScene> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandRolePropScene::getProjectId, projectId);
        wrapper.eq(RightHandRolePropScene::getAssetType, "character");
        wrapper.eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL);
        return (int) rpsService.count(wrapper);
    }

    public ExistingAssetLib loadExistingAssets(Long projectId, Long episodeId) {
        ExistingAssetLib lib = new ExistingAssetLib();
        LambdaQueryWrapper<RightHandRolePropScene> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandRolePropScene::getProjectId, projectId);
        if (Objects.nonNull(episodeId)) {
            wrapper.eq(RightHandRolePropScene::getEpisodeId, episodeId);
        }
        wrapper.eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.select(
                RightHandRolePropScene::getId,
                RightHandRolePropScene::getAssetType,
                RightHandRolePropScene::getName,
                RightHandRolePropScene::getAliasesName);
        List<RightHandRolePropScene> existingList = rpsService.list(wrapper);

        for (RightHandRolePropScene asset : existingList) {
            String name = asset.getName();
            if (StrUtil.isBlank(name)) {
                continue;
            }
            List<String> aliases = parseAliases(name, asset.getAliasesName());
            switch (asset.getAssetType()) {
                case "character" -> lib.addCharacter(name, aliases);
                case "scene" -> lib.addScene(name, asset.getId());
                case "prop" -> lib.addProp(name, aliases);
                default -> {}
            }
        }
        return lib;
    }

    private record ReplayCacheKey(
            Long parentTaskId,
            Long userId,
            String bizTaskType,
            String modelCode,
            String currentTraceId,
            String priorTraceId) {}

    private record CachedReplayResults(
            Map<String, List<MediaTaskResponse>> resultsByIdentity,
            Map<String, List<MediaTaskResponse>> resultsByStableSlot,
            long expireAt,
            long textChars) {}

    private Map<String, Object> buildLlmOptions(boolean structuredOutput) {
        return buildLlmOptions(null, null, structuredOutput);
    }

    private Map<String, Object> buildLlmOptions(
            String callIdentity, Integer requestedOutputTokens, boolean structuredOutput) {
        Map<String, Object> options = new java.util.HashMap<>();
        int outputTokens = resolveOutputTokenCap(callIdentity, requestedOutputTokens);
        if (outputTokens > 0) {
            options.put("max_tokens", outputTokens);
        }
        options.put(TextReasoningOptionsResolver.ENABLED_KEY, Boolean.FALSE);
        options.put(
                cn.tolim.righthand.application.core.media.provider.StructuredOutputSupport.ENABLED_KEY,
                structuredOutput);
        return options;
    }

    public int resolveStoryboardScriptOutputTokens(int sourceChars, boolean writerOutput) {
        long scaled = (long) Math.max(0, sourceChars)
                * (writerOutput ? WRITER_OUTPUT_TOKENS_PER_SOURCE_CHAR : STANDARD_OUTPUT_TOKENS_PER_SOURCE_CHAR);
        int minimum = positiveOrDefault(storyboardScriptMinTokens, 16384);
        int maximum = Math.min(resolveGlobalOutputCap(), positiveOrDefault(storyboardScriptMaxTokens, 49152));
        if (maximum < minimum) {
            minimum = maximum;
        }
        return (int) Math.max(minimum, Math.min(scaled, maximum));
    }

    public int resolveStructuredOutputTokens(int sourceUnits, int tokensPerUnit) {
        long scaled = (long) Math.max(0, sourceUnits) * Math.max(1, tokensPerUnit);
        int minimum = Math.min(resolveGlobalOutputCap(), positiveOrDefault(llmStructuredMaxTokens, 8192));
        int maximum = Math.min(resolveGlobalOutputCap(), positiveOrDefault(storyboardScriptMaxTokens, 49152));
        return (int) Math.max(minimum, Math.min(scaled, maximum));
    }

    private int resolveOutputTokenCap(String callIdentity, Integer requestedOutputTokens) {
        int globalCap = resolveGlobalOutputCap();
        if (requestedOutputTokens != null && requestedOutputTokens > 0) {
            return Math.min(globalCap, requestedOutputTokens);
        }
        if (StrUtil.isBlank(callIdentity)) {
            return globalCap;
        }
        if (callIdentity.startsWith("stage=script_direct") || callIdentity.startsWith("stage=script_scene")) {
            return Math.min(globalCap, positiveOrDefault(storyboardScriptMaxTokens, 49152));
        }
        return Math.min(globalCap, positiveOrDefault(llmStructuredMaxTokens, 8192));
    }

    private int resolveGlobalOutputCap() {
        int configured = positiveOrDefault(llmMaxTokens, TextOutputLimitResolver.FALLBACK_OUTPUT_TOKENS);
        return Math.min(configured, TextOutputLimitResolver.ABSOLUTE_OUTPUT_TOKENS);
    }

    private int positiveOrDefault(int value, int fallback) {
        return value > 0 ? value : fallback;
    }

    public void applyLlmBillingLimits(Map<String, Object> billingParams, int expectedCallCount) {
        if (billingParams == null) {
            return;
        }
        int providerCap = llmMaxTokens > 0
                ? Math.min(llmMaxTokens, TextOutputLimitResolver.ABSOLUTE_OUTPUT_TOKENS)
                : TextOutputLimitResolver.FALLBACK_OUTPUT_TOKENS;
        billingParams.put("providerOutputTokenCap", providerCap);
        billingParams.put("billingOutputTokenCeiling", TextOutputLimitResolver.billingCeiling(providerCap));
        billingParams.put("expectedCallCount", Math.max(1, expectedCallCount));
    }

    public JsonNode callLlm(String systemPrompt, String modelCode, Long bizTaskId, Long userId) {
        return callLlm(systemPrompt, modelCode, bizTaskId, userId, null);
    }

    public JsonNode callLlm(
            String systemPrompt, String modelCode, Long bizTaskId, Long userId, String taskPromptDigest) {
        MediaTextGenerateRequest textRequest = new MediaTextGenerateRequest();
        textRequest.setModelName(modelCode);
        textRequest.setBizTaskId(bizTaskId);
        textRequest.setBizTaskType(BIZ_TASK_TYPE_EXTRACT);
        textRequest.setUserId(userId);
        textRequest.setPreferNonStream(true);
        textRequest.setStream(Boolean.FALSE);
        textRequest.setReasoningEnabled(Boolean.FALSE);
        textRequest.setIncludeReasoning(Boolean.FALSE);
        textRequest.setOptions(buildLlmOptions(true));
        textRequest.setTaskPromptDigest(taskPromptDigest);
        textRequest.setMessages(buildMessages(systemPrompt, null, modelCode));
        applyTextCallBilling(textRequest, bizTaskId, BIZ_TASK_TYPE_EXTRACT, modelCode, null, null);

        MediaTaskResponse taskResponse = mediaGenerationService.generateText(textRequest);
        MediaTaskResponse finalResponse = resolveLlmResponse(taskResponse);

        String textContent = finalResponse.getTextContent();
        if (StrUtil.isBlank(textContent)) {
            log.error(Messages.get("log.application_core.rps.helper.asset_extract_helper.5"));
            throw new RuntimeException(Messages.get("error.application_core.rps.helper.asset_extract_helper.1"));
        }
        return parseAiResponse(textContent);
    }

    public JsonNode callLlm(
            String systemPrompt,
            String userContent,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest) {
        MediaTextGenerateRequest textRequest = new MediaTextGenerateRequest();
        textRequest.setModelName(modelCode);
        textRequest.setBizTaskId(bizTaskId);
        textRequest.setBizTaskType(BIZ_TASK_TYPE_EXTRACT);
        textRequest.setUserId(userId);
        textRequest.setPreferNonStream(true);
        textRequest.setStream(Boolean.FALSE);
        textRequest.setReasoningEnabled(Boolean.FALSE);
        textRequest.setIncludeReasoning(Boolean.FALSE);
        textRequest.setOptions(buildLlmOptions(true));
        textRequest.setTaskPromptDigest(taskPromptDigest);
        textRequest.setMessages(buildMessages(systemPrompt, userContent, modelCode));
        applyTextCallBilling(textRequest, bizTaskId, BIZ_TASK_TYPE_EXTRACT, modelCode, null, null);

        MediaTaskResponse taskResponse = mediaGenerationService.generateText(textRequest);
        MediaTaskResponse finalResponse = resolveLlmResponse(taskResponse);

        String textContent = finalResponse.getTextContent();
        if (StrUtil.isBlank(textContent)) {
            log.error(Messages.get("log.application_core.rps.helper.asset_extract_helper.5"));
            throw new RuntimeException(Messages.get("error.application_core.rps.helper.asset_extract_helper.1"));
        }
        return parseAiResponse(textContent);
    }

    public String callLlmRaw(String systemPrompt, String userContent, String modelCode, Long bizTaskId, Long userId) {
        return callLlmRaw(systemPrompt, userContent, modelCode, bizTaskId, userId, null);
    }

    public String callLlmRaw(
            String systemPrompt,
            String userContent,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest) {
        return callLlmRaw(
                systemPrompt, userContent, modelCode, bizTaskId, userId, taskPromptDigest, BIZ_TASK_TYPE_EXTRACT);
    }

    public String callLlmRaw(
            String systemPrompt,
            String userContent,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest,
            String bizTaskType) {
        return callLlmRaw(systemPrompt, userContent, modelCode, bizTaskId, userId, taskPromptDigest, bizTaskType, null);
    }

    public String callLlmRaw(
            String systemPrompt,
            String userContent,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest,
            String bizTaskType,
            String callIdentity) {
        return callLlmRaw(
                systemPrompt,
                userContent,
                modelCode,
                bizTaskId,
                userId,
                taskPromptDigest,
                bizTaskType,
                callIdentity,
                StrUtil::isNotBlank);
    }

    public String callLlmRaw(
            String systemPrompt,
            String userContent,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest,
            String bizTaskType,
            String callIdentity,
            java.util.function.Predicate<String> replayValidator) {
        return callLlmRaw(
                systemPrompt,
                userContent,
                modelCode,
                bizTaskId,
                userId,
                taskPromptDigest,
                bizTaskType,
                callIdentity,
                replayValidator,
                null);
    }

    public String callLlmRaw(
            String systemPrompt,
            String userContent,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest,
            String bizTaskType,
            String callIdentity,
            java.util.function.Predicate<String> replayValidator,
            String expectedTraceId) {
        return callLlmRaw(
                systemPrompt,
                userContent,
                modelCode,
                bizTaskId,
                userId,
                taskPromptDigest,
                bizTaskType,
                callIdentity,
                replayValidator,
                expectedTraceId,
                null);
    }

    public String callLlmRaw(
            String systemPrompt,
            String userContent,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest,
            String bizTaskType,
            String callIdentity,
            java.util.function.Predicate<String> replayValidator,
            String expectedTraceId,
            Integer requestedOutputTokens) {
        return callLlmRaw(
                systemPrompt,
                userContent,
                modelCode,
                bizTaskId,
                userId,
                taskPromptDigest,
                bizTaskType,
                callIdentity,
                replayValidator,
                expectedTraceId,
                requestedOutputTokens,
                null);
    }

    public String callLlmRaw(
            String systemPrompt,
            String userContent,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest,
            String bizTaskType,
            String callIdentity,
            java.util.function.Predicate<String> replayValidator,
            String expectedTraceId,
            Integer requestedOutputTokens,
            String businessFuncCode) {
        MediaTaskResponse finalResponse = callLlmRawForResponse(
                systemPrompt,
                userContent,
                modelCode,
                bizTaskId,
                userId,
                taskPromptDigest,
                bizTaskType,
                callIdentity,
                replayValidator,
                expectedTraceId,
                requestedOutputTokens,
                businessFuncCode);
        return finalResponse == null ? null : finalResponse.getTextContent();
    }

    public String callLlmStructured(
            String systemPrompt,
            String userContent,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest,
            String bizTaskType,
            String callIdentity,
            java.util.function.Predicate<String> replayValidator,
            String expectedTraceId,
            Integer requestedOutputTokens,
            String businessFuncCode) {
        MediaTaskResponse finalResponse = callLlmForResponse(
                systemPrompt,
                userContent,
                modelCode,
                bizTaskId,
                userId,
                taskPromptDigest,
                bizTaskType,
                callIdentity,
                replayValidator,
                expectedTraceId,
                requestedOutputTokens,
                businessFuncCode,
                true);
        return finalResponse == null ? null : finalResponse.getTextContent();
    }

    public MediaTaskResponse callLlmRawForResponse(
            String systemPrompt,
            String userContent,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest,
            String bizTaskType) {
        return callLlmRawForResponse(
                systemPrompt, userContent, modelCode, bizTaskId, userId, taskPromptDigest, bizTaskType, null);
    }

    public MediaTaskResponse callLlmRawForResponse(
            String systemPrompt,
            String userContent,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest,
            String bizTaskType,
            String callIdentity) {
        return callLlmRawForResponse(
                systemPrompt,
                userContent,
                modelCode,
                bizTaskId,
                userId,
                taskPromptDigest,
                bizTaskType,
                callIdentity,
                StrUtil::isNotBlank);
    }

    public MediaTaskResponse callLlmRawForResponse(
            String systemPrompt,
            String userContent,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest,
            String bizTaskType,
            String callIdentity,
            java.util.function.Predicate<String> replayValidator) {
        return callLlmRawForResponse(
                systemPrompt,
                userContent,
                modelCode,
                bizTaskId,
                userId,
                taskPromptDigest,
                bizTaskType,
                callIdentity,
                replayValidator,
                null);
    }

    public MediaTaskResponse callLlmRawForResponse(
            String systemPrompt,
            String userContent,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest,
            String bizTaskType,
            String callIdentity,
            java.util.function.Predicate<String> replayValidator,
            String expectedTraceId) {
        return callLlmRawForResponse(
                systemPrompt,
                userContent,
                modelCode,
                bizTaskId,
                userId,
                taskPromptDigest,
                bizTaskType,
                callIdentity,
                replayValidator,
                expectedTraceId,
                null);
    }

    public MediaTaskResponse callLlmRawForResponse(
            String systemPrompt,
            String userContent,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest,
            String bizTaskType,
            String callIdentity,
            java.util.function.Predicate<String> replayValidator,
            String expectedTraceId,
            Integer requestedOutputTokens) {
        return callLlmRawForResponse(
                systemPrompt,
                userContent,
                modelCode,
                bizTaskId,
                userId,
                taskPromptDigest,
                bizTaskType,
                callIdentity,
                replayValidator,
                expectedTraceId,
                requestedOutputTokens,
                null);
    }

    public MediaTaskResponse callLlmRawForResponse(
            String systemPrompt,
            String userContent,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest,
            String bizTaskType,
            String callIdentity,
            java.util.function.Predicate<String> replayValidator,
            String expectedTraceId,
            Integer requestedOutputTokens,
            String businessFuncCode) {
        return callLlmForResponse(
                systemPrompt,
                userContent,
                modelCode,
                bizTaskId,
                userId,
                taskPromptDigest,
                bizTaskType,
                callIdentity,
                replayValidator,
                expectedTraceId,
                requestedOutputTokens,
                businessFuncCode,
                false);
    }

    public MediaTaskResponse callLlmStructuredForResponse(
            String systemPrompt,
            String userContent,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest,
            String bizTaskType,
            String callIdentity,
            java.util.function.Predicate<String> replayValidator,
            String expectedTraceId,
            Integer requestedOutputTokens,
            String businessFuncCode) {
        return callLlmForResponse(
                systemPrompt,
                userContent,
                modelCode,
                bizTaskId,
                userId,
                taskPromptDigest,
                bizTaskType,
                callIdentity,
                replayValidator,
                expectedTraceId,
                requestedOutputTokens,
                businessFuncCode,
                true);
    }

    private MediaTaskResponse callLlmForResponse(
            String systemPrompt,
            String userContent,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest,
            String bizTaskType,
            String callIdentity,
            java.util.function.Predicate<String> replayValidator,
            String expectedTraceId,
            Integer requestedOutputTokens,
            String businessFuncCode,
            boolean structuredOutput) {
        MediaTextGenerateRequest textRequest = new MediaTextGenerateRequest();
        textRequest.setModelName(modelCode);
        textRequest.setBizTaskId(bizTaskId);
        textRequest.setBizTaskType(StrUtil.isNotBlank(bizTaskType) ? bizTaskType : BIZ_TASK_TYPE_EXTRACT);
        textRequest.setUserId(userId);
        textRequest.setPreferNonStream(true);
        textRequest.setStream(Boolean.FALSE);
        textRequest.setReasoningEnabled(Boolean.FALSE);
        textRequest.setIncludeReasoning(Boolean.FALSE);
        textRequest.setOptions(buildLlmOptions(callIdentity, requestedOutputTokens, structuredOutput));
        textRequest.setTaskPromptDigest(taskPromptDigest);
        textRequest.setMessages(buildMessages(systemPrompt, userContent, modelCode));
        applyBusinessModelContext(textRequest, businessFuncCode);
        modelCode = textRequest.getModelName();
        TextCallBillingContext billingContext = applyTextCallBilling(
                textRequest, bizTaskId, textRequest.getBizTaskType(), modelCode, callIdentity, expectedTraceId);

        MediaTaskResponse replay = findSuccessfulLlmResponseForResume(
                bizTaskId,
                userId,
                textRequest.getBizTaskType(),
                modelCode,
                textRequest.getCallIdentity(),
                billingContext,
                replayValidator);
        if (Objects.nonNull(replay)) {
            return replay;
        }

        MediaTaskResponse taskResponse = mediaGenerationService.generateText(textRequest);
        return resolveLlmResponse(taskResponse);
    }

    public JsonNode callLlmWithInputs(
            String promptTemplate,
            Map<String, String> userInputs,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest) {
        return callLlmWithInputs(promptTemplate, userInputs, modelCode, bizTaskId, userId, taskPromptDigest, null);
    }

    public JsonNode callLlmWithInputs(
            String promptTemplate,
            Map<String, String> userInputs,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest,
            String callIdentity) {
        return callLlmWithInputs(
                promptTemplate, userInputs, modelCode, bizTaskId, userId, taskPromptDigest, callIdentity, node -> true);
    }

    public JsonNode callLlmWithInputs(
            String promptTemplate,
            Map<String, String> userInputs,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest,
            String callIdentity,
            java.util.function.Predicate<JsonNode> replayValidator) {
        return callLlmWithInputs(
                promptTemplate,
                userInputs,
                modelCode,
                bizTaskId,
                userId,
                taskPromptDigest,
                callIdentity,
                replayValidator,
                null);
    }

    public JsonNode callLlmWithInputs(
            String promptTemplate,
            Map<String, String> userInputs,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest,
            String callIdentity,
            java.util.function.Predicate<JsonNode> replayValidator,
            String expectedTraceId) {
        return callLlmWithInputs(
                promptTemplate,
                userInputs,
                modelCode,
                bizTaskId,
                userId,
                taskPromptDigest,
                callIdentity,
                replayValidator,
                expectedTraceId,
                null);
    }

    public JsonNode callLlmWithInputs(
            String promptTemplate,
            Map<String, String> userInputs,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest,
            String callIdentity,
            java.util.function.Predicate<JsonNode> replayValidator,
            String expectedTraceId,
            Integer requestedOutputTokens) {
        return callLlmWithInputs(
                promptTemplate,
                userInputs,
                modelCode,
                bizTaskId,
                userId,
                taskPromptDigest,
                callIdentity,
                replayValidator,
                expectedTraceId,
                requestedOutputTokens,
                null);
    }

    public JsonNode callLlmWithInputs(
            String promptTemplate,
            Map<String, String> userInputs,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest,
            String callIdentity,
            java.util.function.Predicate<JsonNode> replayValidator,
            String expectedTraceId,
            Integer requestedOutputTokens,
            String businessFuncCode) {
        String textContent = callLlmRawWithInputsInternal(
                promptTemplate,
                userInputs,
                modelCode,
                bizTaskId,
                userId,
                taskPromptDigest,
                BIZ_TASK_TYPE_EXTRACT,
                callIdentity,
                raw -> isReplayJsonValid(raw, replayValidator),
                expectedTraceId,
                requestedOutputTokens,
                businessFuncCode,
                true);
        if (StrUtil.isBlank(textContent)) {
            log.error(Messages.get("log.application_core.rps.helper.asset_extract_helper.5"));
            throw new RuntimeException(Messages.get("error.application_core.rps.helper.asset_extract_helper.1"));
        }
        return parseAiResponse(textContent);
    }

    public String buildLlmCallIdentity(
            String baseIdentity, String promptTemplate, Map<String, String> userInputs, String modelCode) {
        String systemPrompt = stripPlaceholders(promptTemplate, userInputs);
        String userContent = buildStructuredUserContent(userInputs);
        return appendInputSha(baseIdentity, buildMessages(systemPrompt, userContent, modelCode), modelCode, null);
    }

    private MediaTaskResponse findSuccessfulLlmResponseForResume(
            Long bizTaskId,
            Long userId,
            String bizTaskType,
            String modelCode,
            String callIdentity,
            TextCallBillingContext billingContext,
            java.util.function.Predicate<String> validator) {
        if (Objects.isNull(billingContext)
                || !billingContext.mediaTaskBilling()
                || !extractBillingService.hasActiveResumeBilling(bizTaskId, billingContext.billingTraceId())
                || Objects.isNull(bizTaskId)
                || Objects.isNull(userId)
                || StrUtil.isBlank(bizTaskType)
                || StrUtil.isBlank(modelCode)
                || StrUtil.isBlank(billingContext.priorBillingTraceId())
                || StrUtil.isBlank(callIdentity)) {
            return null;
        }
        ReplayCacheKey cacheKey = new ReplayCacheKey(
                bizTaskId,
                userId,
                bizTaskType,
                modelCode,
                billingContext.billingTraceId(),
                billingContext.priorBillingTraceId());
        long now = System.currentTimeMillis();
        CachedReplayResults cached = getCachedReplayResults(cacheKey, now);
        if (Objects.isNull(cached) || cached.expireAt() <= now) {
            cached = loadSuccessfulReplayResults(cacheKey, now);
            cacheReplayResults(cacheKey, cached, now);
        }
        List<MediaTaskResponse> exactCandidates = cached.resultsByIdentity().getOrDefault(callIdentity, List.of());
        List<MediaTaskResponse> replayCandidates = exactCandidates.isEmpty()
                ? cached.resultsByStableSlot().getOrDefault(stableCallSlot(callIdentity), List.of())
                : exactCandidates;
        for (MediaTaskResponse replay : replayCandidates) {
            try {
                if (validator != null && !validator.test(replay.getTextContent())) {
                    log.warn(Messages.get(
                            "log.application_core.rps.helper.asset_extract_helper.6",
                            bizTaskId,
                            callIdentity,
                            replay.getTaskId()));
                    continue;
                }
                log.info(Messages.get(
                        "log.application_core.rps.helper.asset_extract_helper.7",
                        bizTaskId,
                        callIdentity,
                        replay.getTaskId()));
                return replay;
            } catch (Exception validationEx) {
                log.warn(Messages.get(
                        "log.application_core.rps.helper.asset_extract_helper.8",
                        bizTaskId,
                        callIdentity,
                        replay.getTaskId()));
            }
        }
        return null;
    }

    private CachedReplayResults getCachedReplayResults(ReplayCacheKey cacheKey, long now) {
        synchronized (successfulReplayCacheLock) {
            removeExpiredReplayEntries(now);
            return successfulReplayCache.get(cacheKey);
        }
    }

    private void cacheReplayResults(ReplayCacheKey cacheKey, CachedReplayResults cached, long now) {
        if (cached.textChars() > REPLAY_CACHE_MAX_TEXT_CHARS) {
            return;
        }
        synchronized (successfulReplayCacheLock) {
            removeExpiredReplayEntries(now);
            CachedReplayResults replaced = successfulReplayCache.put(cacheKey, cached);
            if (Objects.nonNull(replaced)) {
                successfulReplayCacheTextChars -= replaced.textChars();
            }
            successfulReplayCacheTextChars += cached.textChars();
            while (successfulReplayCache.size() > REPLAY_CACHE_MAX_ENTRIES
                    || successfulReplayCacheTextChars > REPLAY_CACHE_MAX_TEXT_CHARS) {
                Map.Entry<ReplayCacheKey, CachedReplayResults> eldest =
                        successfulReplayCache.entrySet().iterator().next();
                successfulReplayCacheTextChars -= eldest.getValue().textChars();
                successfulReplayCache.remove(eldest.getKey());
            }
        }
    }

    private void removeExpiredReplayEntries(long now) {
        var iterator = successfulReplayCache.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<ReplayCacheKey, CachedReplayResults> entry = iterator.next();
            boolean inactive = !extractBillingService.hasActiveResumeBilling(
                    entry.getKey().parentTaskId(), entry.getKey().currentTraceId());
            if (entry.getValue().expireAt() <= now || inactive) {
                successfulReplayCacheTextChars -= entry.getValue().textChars();
                iterator.remove();
            }
        }
    }

    private CachedReplayResults loadSuccessfulReplayResults(ReplayCacheKey cacheKey, long now) {
        List<RightHandMediaTask> candidates = mediaTaskService.list(Wrappers.<RightHandMediaTask>lambdaQuery()
                .select(
                        RightHandMediaTask::getId, RightHandMediaTask::getModelName,
                        RightHandMediaTask::getRequestJson, RightHandMediaTask::getResultText)
                .eq(RightHandMediaTask::getBizTaskId, cacheKey.parentTaskId())
                .eq(RightHandMediaTask::getBizTaskType, cacheKey.bizTaskType())
                .eq(RightHandMediaTask::getMediaType, "TEXT")
                .eq(RightHandMediaTask::getStatus, LLM_STATUS_SUCCEEDED)
                .eq(RightHandMediaTask::getUserId, cacheKey.userId())
                .eq(RightHandMediaTask::getModelName, cacheKey.modelCode())
                .isNotNull(RightHandMediaTask::getResultText)
                .orderByDesc(RightHandMediaTask::getId));
        Map<String, List<MediaTaskResponse>> results = new LinkedHashMap<>();
        Map<String, List<MediaTaskResponse>> slotResults = new LinkedHashMap<>();
        long textChars = 0L;
        for (RightHandMediaTask candidate : candidates) {
            try {
                JsonNode request = OBJECT_MAPPER.readTree(candidate.getRequestJson());
                String identity = request.path("callIdentity").asText();
                String attemptId = request.path("billingAttemptId").asText();
                if (StrUtil.isBlank(identity)
                        || StrUtil.isBlank(candidate.getResultText())
                        || request.path("billingExempt").asBoolean(false)
                        || !Objects.equals(cacheKey.priorTraceId(), attemptId)) {
                    continue;
                }
                MediaTaskResponse response = MediaTaskResponse.builder()
                        .taskId(candidate.getId())
                        .mediaType("TEXT")
                        .modelName(candidate.getModelName())
                        .status(LLM_STATUS_SUCCEEDED)
                        .textContent(candidate.getResultText())
                        .build();
                if (!results.containsKey(identity)) {
                    results.put(identity, List.of(response));
                    textChars += candidate.getResultText().length();
                }
                slotResults.putIfAbsent(stableCallSlot(identity), List.of(response));
            } catch (Exception replayEx) {
                log.warn(Messages.get(
                        "log.application_core.rps.helper.asset_extract_helper.9",
                        cacheKey.parentTaskId(),
                        candidate.getId(),
                        replayEx.getMessage()));
            }
        }
        Map<String, List<MediaTaskResponse>> immutableResults = new LinkedHashMap<>();
        results.forEach((identity, responses) -> immutableResults.put(identity, List.copyOf(responses)));
        Map<String, List<MediaTaskResponse>> immutableSlotResults = new LinkedHashMap<>();
        slotResults.forEach((slot, responses) -> immutableSlotResults.put(slot, List.copyOf(responses)));
        return new CachedReplayResults(
                Map.copyOf(immutableResults),
                Map.copyOf(immutableSlotResults),
                now + REPLAY_CACHE_TTL_MILLIS,
                textChars);
    }

    private String stableCallSlot(String callIdentity) {
        if (StrUtil.isBlank(callIdentity)) {
            return callIdentity;
        }
        int marker = callIdentity.lastIndexOf(CALL_INPUT_SHA_MARKER);
        return marker >= 0 ? callIdentity.substring(0, marker) : callIdentity;
    }

    private boolean isReplayJsonValid(String replayText, java.util.function.Predicate<JsonNode> replayValidator) {
        try {
            JsonNode parsed = parseAiResponse(replayText);
            return replayValidator == null || replayValidator.test(parsed);
        } catch (Exception e) {
            return false;
        }
    }

    public int estimateLlmInputChars(String systemPrompt, String userContent, String modelCode) {
        long totalChars;
        if (resolveSupportsSystemPrompt(modelCode)) {
            totalChars = (long) StrUtil.length(systemPrompt) + StrUtil.length(userContent);
        } else {
            totalChars = StrUtil.length("【系统指令】\n") + (long) StrUtil.length(systemPrompt);
            if (StrUtil.isNotBlank(userContent)) {
                totalChars += StrUtil.length("\n\n【输入数据】\n") + (long) StrUtil.length(userContent);
            }
        }
        return (int) Math.min(totalChars, Integer.MAX_VALUE);
    }

    public int estimateLlmInputCharsWithInputs(
            String promptTemplate, Map<String, String> userInputs, String modelCode) {
        String systemPrompt = stripPlaceholders(promptTemplate, userInputs);
        String userContent = buildStructuredUserContent(userInputs);
        return estimateLlmInputChars(systemPrompt, userContent, modelCode);
    }

    public String callLlmRawWithInputs(
            String promptTemplate,
            Map<String, String> userInputs,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest,
            String bizTaskType) {
        return callLlmRawWithInputs(
                promptTemplate, userInputs, modelCode, bizTaskId, userId, taskPromptDigest, bizTaskType, null);
    }

    public String callLlmRawWithInputs(
            String promptTemplate,
            Map<String, String> userInputs,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest,
            String bizTaskType,
            String callIdentity) {
        return callLlmRawWithInputsInternal(
                promptTemplate,
                userInputs,
                modelCode,
                bizTaskId,
                userId,
                taskPromptDigest,
                bizTaskType,
                callIdentity,
                StrUtil::isNotBlank,
                null,
                null);
    }

    public String callLlmRawWithInputs(
            String promptTemplate,
            Map<String, String> userInputs,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest,
            String bizTaskType,
            String callIdentity,
            java.util.function.Predicate<String> replayValidator) {
        return callLlmRawWithInputs(
                promptTemplate,
                userInputs,
                modelCode,
                bizTaskId,
                userId,
                taskPromptDigest,
                bizTaskType,
                callIdentity,
                replayValidator,
                null);
    }

    public String callLlmRawWithInputs(
            String promptTemplate,
            Map<String, String> userInputs,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest,
            String bizTaskType,
            String callIdentity,
            java.util.function.Predicate<String> replayValidator,
            String expectedTraceId) {
        return callLlmRawWithInputsInternal(
                promptTemplate,
                userInputs,
                modelCode,
                bizTaskId,
                userId,
                taskPromptDigest,
                bizTaskType,
                callIdentity,
                replayValidator,
                expectedTraceId,
                null);
    }

    public String callLlmRawWithInputs(
            String promptTemplate,
            Map<String, String> userInputs,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest,
            String bizTaskType,
            String callIdentity,
            java.util.function.Predicate<String> replayValidator,
            String expectedTraceId,
            String businessFuncCode) {
        return callLlmRawWithInputsInternal(
                promptTemplate,
                userInputs,
                modelCode,
                bizTaskId,
                userId,
                taskPromptDigest,
                bizTaskType,
                callIdentity,
                replayValidator,
                expectedTraceId,
                null,
                businessFuncCode,
                true);
    }

    private String callLlmRawWithInputsInternal(
            String promptTemplate,
            Map<String, String> userInputs,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest,
            String bizTaskType,
            String callIdentity,
            java.util.function.Predicate<String> replayValidator,
            String expectedTraceId,
            Integer requestedOutputTokens) {
        return callLlmRawWithInputsInternal(
                promptTemplate,
                userInputs,
                modelCode,
                bizTaskId,
                userId,
                taskPromptDigest,
                bizTaskType,
                callIdentity,
                replayValidator,
                expectedTraceId,
                requestedOutputTokens,
                null,
                true);
    }

    private String callLlmRawWithInputsInternal(
            String promptTemplate,
            Map<String, String> userInputs,
            String modelCode,
            Long bizTaskId,
            Long userId,
            String taskPromptDigest,
            String bizTaskType,
            String callIdentity,
            java.util.function.Predicate<String> replayValidator,
            String expectedTraceId,
            Integer requestedOutputTokens,
            String businessFuncCode,
            boolean structuredOutput) {
        String systemPrompt = stripPlaceholders(promptTemplate, userInputs);
        String userContent = buildStructuredUserContent(userInputs);

        MediaTextGenerateRequest textRequest = new MediaTextGenerateRequest();
        textRequest.setModelName(modelCode);
        textRequest.setBizTaskId(bizTaskId);
        textRequest.setBizTaskType(StrUtil.isNotBlank(bizTaskType) ? bizTaskType : BIZ_TASK_TYPE_EXTRACT);
        textRequest.setUserId(userId);
        textRequest.setPreferNonStream(true);
        textRequest.setStream(Boolean.FALSE);
        textRequest.setReasoningEnabled(Boolean.FALSE);
        textRequest.setIncludeReasoning(Boolean.FALSE);
        textRequest.setOptions(buildLlmOptions(callIdentity, requestedOutputTokens, structuredOutput));
        textRequest.setTaskPromptDigest(taskPromptDigest);
        textRequest.setMessages(buildMessages(systemPrompt, userContent, modelCode));
        applyBusinessModelContext(textRequest, businessFuncCode);
        modelCode = textRequest.getModelName();
        TextCallBillingContext billingContext = applyTextCallBilling(
                textRequest, bizTaskId, textRequest.getBizTaskType(), modelCode, callIdentity, expectedTraceId);

        MediaTaskResponse replay = findSuccessfulLlmResponseForResume(
                bizTaskId,
                userId,
                textRequest.getBizTaskType(),
                modelCode,
                textRequest.getCallIdentity(),
                billingContext,
                replayValidator == null ? StrUtil::isNotBlank : replayValidator);
        if (Objects.nonNull(replay)) {
            return replay.getTextContent();
        }

        MediaTaskResponse taskResponse = mediaGenerationService.generateText(textRequest);
        MediaTaskResponse finalResponse = resolveLlmResponse(taskResponse);
        return finalResponse.getTextContent();
    }

    public String businessFunctionForAgent(String agentCode) {
        RightHandAgent agent = rightHandAgentService.getByAgentCode(agentCode);
        if (agent == null || StrUtil.isBlank(agent.getBizCategoryCode())) {
            log.info(Messages.get("log.application_core.rps.helper.asset_extract_helper.10", agentCode));
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.application_core.rps.helper.asset_extract_helper.2"));
        }
        return agent.getBizCategoryCode();
    }

    private void applyBusinessModelContext(MediaTextGenerateRequest request, String functionCode) {
        if (StrUtil.isBlank(functionCode)) return;
        AiModelConfigVo config = aiModelConfigService.selectForBusiness(request.getModelName(), functionCode, null);
        if (config == null)
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.application_core.agent.agent_model_resolver.3"));
        request.setBusinessFuncCode(functionCode);
        request.setCapabilityCode(config.getCapabilityCode());
        modelInvocationResolver.normalize(config, request);
    }

    private TextCallBillingContext applyTextCallBilling(
            MediaTextGenerateRequest request,
            Long parentTaskId,
            String bizTaskType,
            String modelCode,
            String callIdentity,
            String expectedTraceId) {
        TextCallBillingContext context = extractBillingService.resolveTextCallBillingContext(parentTaskId);
        if (request.getProjectId() == null) {
            request.setProjectId(context.projectId());
        }
        if (request.getEpisodeId() == null) {
            request.setEpisodeId(context.episodeId());
        }
        if (StrUtil.isBlank(expectedTraceId)) {
            if (context.mediaTaskBilling()) {
                throw new TextTaskExecutionRejectedException();
            }
        } else if (!Objects.equals(expectedTraceId, context.billingTraceId())) {
            throw new TextTaskExecutionRejectedException();
        }
        request.setBillingExempt(!context.mediaTaskBilling());
        if (StrUtil.isNotBlank(callIdentity)) {
            request.setCallIdentity(
                    appendInputSha(callIdentity, request.getMessages(), modelCode, request.getInvocationIdentity()));
        }
        if (!context.mediaTaskBilling()) {
            return context;
        }
        if (StrUtil.isBlank(callIdentity)) {
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.application_core.rps.helper.asset_extract_helper.3"));
        }
        String normalizedIdentity = request.getCallIdentity();
        String identityMaterial = String.join(
                "|",
                StrUtil.blankToDefault(context.parentTaskType(), "unknown"),
                String.valueOf(parentTaskId),
                context.billingTraceId(),
                StrUtil.blankToDefault(bizTaskType, BIZ_TASK_TYPE_EXTRACT),
                normalizedIdentity,
                StrUtil.blankToDefault(modelCode, "unknown"));
        request.setBillingAttemptId(context.billingTraceId());
        request.setCallIdentity(normalizedIdentity);
        request.setCallId(SecureUtil.sha256(identityMaterial));
        return context;
    }

    private String appendInputSha(
            String callIdentity,
            List<MediaTextGenerateRequest.TextMessageItem> messages,
            String modelCode,
            String invocationIdentity) {
        if (StrUtil.isBlank(callIdentity)) {
            return callIdentity;
        }
        String baseIdentity = callIdentity.trim();
        int existingMarker = baseIdentity.lastIndexOf(CALL_INPUT_SHA_MARKER);
        if (existingMarker >= 0) {
            baseIdentity = baseIdentity.substring(0, existingMarker);
        }
        try {
            String inputMaterial = StrUtil.blankToDefault(modelCode, "unknown") + "|"
                    + OBJECT_MAPPER.writeValueAsString(messages == null ? List.of() : messages)
                    + (invocationIdentity == null ? "" : "|" + invocationIdentity);
            return baseIdentity + CALL_INPUT_SHA_MARKER + SecureUtil.sha256(inputMaterial);
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.rps.helper.asset_extract_helper.11", baseIdentity), e);
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.application_core.rps.helper.asset_extract_helper.4"));
        }
    }

    private List<MediaTextGenerateRequest.TextMessageItem> buildMessages(
            String systemPrompt, String userContent, String modelCode) {
        List<MediaTextGenerateRequest.TextMessageItem> messages = new ArrayList<>();
        boolean supportsSystem = resolveSupportsSystemPrompt(modelCode);

        if (supportsSystem) {
            MediaTextGenerateRequest.TextMessageItem systemMsg = new MediaTextGenerateRequest.TextMessageItem();
            systemMsg.setRole("system");
            systemMsg.setContent(systemPrompt);
            messages.add(systemMsg);

            if (StrUtil.isNotBlank(userContent)) {
                MediaTextGenerateRequest.TextMessageItem userMsg = new MediaTextGenerateRequest.TextMessageItem();
                userMsg.setRole("user");
                userMsg.setContent(userContent);
                messages.add(userMsg);
            }
        } else {
            StringBuilder merged = new StringBuilder();
            merged.append("【系统指令】\n");
            merged.append(systemPrompt);
            if (StrUtil.isNotBlank(userContent)) {
                merged.append("\n\n【输入数据】\n");
                merged.append(userContent);
            }
            MediaTextGenerateRequest.TextMessageItem userMsg = new MediaTextGenerateRequest.TextMessageItem();
            userMsg.setRole("user");
            userMsg.setContent(merged.toString());
            messages.add(userMsg);

            log.info(Messages.get("log.application_core.rps.helper.asset_extract_helper.12", merged.length(), merged));
        }
        return messages;
    }

    private boolean resolveSupportsSystemPrompt(String modelCode) {
        if (StrUtil.isBlank(modelCode)) {
            return true;
        }
        long now = System.currentTimeMillis();
        CachedFlag cached = supportsSystemPromptCache.get(modelCode);
        if (cached != null && cached.expireAt > now) {
            return cached.value;
        }
        boolean supports = true;
        try {
            AiModelConfigVo config = aiModelConfigService.selectByModelCode(modelCode);
            if (config != null && config.getSupportsSystemPrompt() != null) {
                supports = config.getSupportsSystemPrompt();
            }
        } catch (Exception e) {
            log.warn(
                    Messages.get("log.application_core.rps.helper.asset_extract_helper.13", modelCode, e.getMessage()));
        }
        supportsSystemPromptCache.put(modelCode, new CachedFlag(supports, now + SUPPORTS_SYSTEM_CACHE_TTL_MS));
        return supports;
    }

    private String stripPlaceholders(String template, Map<String, String> inputs) {
        if (StrUtil.isBlank(template) || inputs == null || inputs.isEmpty()) {
            return template;
        }
        String result = template;
        for (String key : inputs.keySet()) {
            if (StrUtil.isBlank(key)) {
                continue;
            }
            String quotedKey = Pattern.quote(key);
            result = result.replaceAll("(?m)^\\s*\\{" + quotedKey + "\\}\\s*$\\r?\\n?", "");
            result = result.replace("{" + key + "}", "[见用户消息: " + key + "]");
        }
        return result;
    }

    private String buildStructuredUserContent(Map<String, String> inputs) {
        if (inputs == null || inputs.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : inputs.entrySet()) {
            String value = StrUtil.blankToDefault(
                    entry.getValue(), Messages.get("error.application_core.rps.helper.asset_extract_helper.11"));
            if (sb.length() > 0) {
                sb.append("\n\n");
            }
            sb.append("[").append(entry.getKey()).append("]\n");
            sb.append(value);
        }
        return sb.toString();
    }

    private MediaTaskResponse resolveLlmResponse(MediaTaskResponse taskResponse) {
        if (Objects.isNull(taskResponse)) {
            log.error(Messages.get("log.application_core.rps.helper.asset_extract_helper.14"));
            throw new RuntimeException(Messages.get("error.application_core.rps.helper.asset_extract_helper.5"));
        }
        if (Objects.equals(LLM_STATUS_SUCCEEDED, taskResponse.getStatus())) {
            return taskResponse;
        }
        if ("FAILED".equals(taskResponse.getStatus())) {
            String errorMsg = taskResponse.getErrorMessage();
            log.error(Messages.get("log.application_core.rps.helper.asset_extract_helper.15", errorMsg));
            throw new RuntimeException(StrUtil.blankToDefault(
                    errorMsg, Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.55")));
        }
        Long mediaTaskId = taskResponse.getTaskId();
        if (mediaTaskId == null) {
            log.error(
                    Messages.get("log.application_core.rps.helper.asset_extract_helper.16", taskResponse.getStatus()));
            throw new RuntimeException(Messages.get("error.application_core.rps.helper.asset_extract_helper.6"));
        }

        log.info(Messages.get(
                "log.application_core.rps.helper.asset_extract_helper.17",
                mediaTaskId,
                taskResponse.getStatus(),
                llmPollTimeoutSeconds));
        long deadline = System.currentTimeMillis() + llmPollTimeoutSeconds * 1000L;

        while (System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(llmPollIntervalSeconds * 1000L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException(Messages.get("error.application_core.rps.helper.asset_extract_helper.7"));
            }

            MediaTaskResponse polled = mediaGenerationService.queryTaskRefresh(mediaTaskId);

            if (Objects.isNull(polled)) {
                log.error(Messages.get("log.application_core.rps.helper.asset_extract_helper.18", mediaTaskId));
                throw new RuntimeException(Messages.get("error.application_core.rps.helper.asset_extract_helper.8"));
            }
            if (Objects.equals(LLM_STATUS_SUCCEEDED, polled.getStatus())) {
                log.info(Messages.get("log.application_core.rps.helper.asset_extract_helper.19", mediaTaskId));
                return polled;
            }
            if ("FAILED".equals(polled.getStatus())) {
                String errorMsg = polled.getErrorMessage();
                log.error(
                        Messages.get("log.application_core.rps.helper.asset_extract_helper.20", mediaTaskId, errorMsg));
                throw new RuntimeException(StrUtil.blankToDefault(
                        errorMsg,
                        Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.55")));
            }
        }

        log.error(Messages.get(
                "log.application_core.rps.helper.asset_extract_helper.21", mediaTaskId, llmPollTimeoutSeconds));
        throw new RuntimeException(Messages.get("error.application_core.rps.helper.asset_extract_helper.9"));
    }

    public JsonNode parseAiResponse(String textContent) {
        String json = textContent.trim();
        if (json.startsWith("```json")) {
            json = json.substring(7);
        } else if (json.startsWith("```")) {
            json = json.substring(3);
        }
        if (json.endsWith("```")) {
            json = json.substring(0, json.length() - 3);
        }
        json = json.trim();
        try {
            return OBJECT_MAPPER.readTree(json);
        } catch (Exception e) {
            String preview = json.length() > 100 ? json.substring(0, 100) + "..." : json;
            String errorMsg = "AI返回内容JSON解析失败: " + preview;
            log.error(Messages.get("log.application_core.rps.helper.asset_extract_helper.22", preview, e.getMessage()));
            throw new RuntimeException(errorMsg);
        }
    }

    public String getJsonText(JsonNode node, String field) {
        JsonNode fieldNode = node.get(field);
        if (Objects.isNull(fieldNode) || fieldNode.isNull()) {
            return "";
        }
        return fieldNode.asText("");
    }

    public List<String> getJsonTextArray(JsonNode node, String field) {
        JsonNode arr = node.get(field);
        if (Objects.isNull(arr) || !arr.isArray()) {
            return new ArrayList<>();
        }
        List<String> result = new ArrayList<>();
        for (JsonNode item : arr) {
            String text = item.asText("").trim();
            if (StrUtil.isNotBlank(text)) {
                result.add(text);
            }
        }
        return result;
    }

    public String loadPromptByName(String promptName) {
        return loadPromptByName(promptName, true);
    }

    public String loadPromptByNameReadOnly(String promptName) {
        return loadPromptByName(promptName, false);
    }

    private String loadPromptByName(String promptName, boolean writeCache) {
        cn.tolim.righthand.application.core.diagnostics.DiagnosticCapture.promptSource(promptName);
        if (StrUtil.isBlank(promptName)) {
            log.error(Messages.get("log.application_core.rps.helper.asset_extract_helper.23"));
            throw new RuntimeException(Messages.get("error.application_core.rps.helper.asset_extract_helper.10"));
        }

        RightHandAgent meta = rightHandAgentService.getPromptMetaByAgentCode(promptName);
        if (Objects.isNull(meta)) {
            log.error(Messages.get("log.application_core.rps.helper.asset_extract_helper.24", promptName));
            throw new RuntimeException(Messages.get("error.application_core.rps.helper.asset_extract_helper.10"));
        }
        if (Objects.nonNull(meta.getStatus()) && !Objects.equals(AGENT_STATUS_ENABLED, meta.getStatus())) {
            log.error(Messages.get(
                    "log.application_core.rps.helper.asset_extract_helper.25", promptName, meta.getStatus()));
            throw new RuntimeException(
                    Messages.get("error.application_core.agent.impl.right_hand_agent_service_impl.3"));
        }

        String basePath = RightHandAppConfig.getProfile() + "/" + PROMPT_LIB_DIR;
        File zhFile = new File(basePath + "/" + promptName + "_zh.txt");
        long agentVersion = promptVersionMillis(meta);
        if (zhFile.exists() && zhFile.lastModified() >= agentVersion) {
            String cached = FileUtil.readString(zhFile, StandardCharsets.UTF_8);
            if (StrUtil.isNotBlank(cached)) {
                return cached;
            }
            log.info(Messages.get(
                    "log.application_core.rps.helper.asset_extract_helper.26", promptName, zhFile.getAbsolutePath()));
        }

        RightHandAgent agent = rightHandAgentService.getByAgentCode(promptName);
        if (Objects.isNull(agent) || StrUtil.isBlank(agent.getPromptContent())) {
            log.error(Messages.get("log.application_core.rps.helper.asset_extract_helper.27", promptName));
            throw new RuntimeException(Messages.get("error.application_core.rps.helper.asset_extract_helper.10"));
        }

        if (!writeCache) {
            return agent.getPromptContent();
        }
        try {
            FileUtil.mkdir(basePath);
            writePromptCache(zhFile, agent.getPromptContent(), agentVersion, promptName);
            log.info(Messages.get(
                    "log.application_core.rps.helper.asset_extract_helper.28", promptName, zhFile.getAbsolutePath()));
        } catch (Exception e) {
            log.error(
                    Messages.get("log.application_core.rps.helper.asset_extract_helper.29", promptName, e.getMessage()),
                    e);
        }
        return agent.getPromptContent();
    }

    private void writePromptCache(File target, String content, long versionMillis, String promptName)
            throws IOException {
        File temp = File.createTempFile(target.getName(), PROMPT_CACHE_TEMP_SUFFIX, target.getParentFile());
        try {
            FileUtil.writeString(content, temp, StandardCharsets.UTF_8);
            if (versionMillis > 0 && !temp.setLastModified(versionMillis)) {
                log.warn(Messages.get("log.application_core.rps.helper.asset_extract_helper.30", promptName));
            }
            try {
                Files.move(
                        temp.toPath(),
                        target.toPath(),
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            FileUtil.del(temp);
        }
    }

    private long promptVersionMillis(RightHandAgent agent) {
        Date version = Objects.nonNull(agent.getUpdateTime()) ? agent.getUpdateTime() : agent.getCreateTime();
        return Objects.isNull(version) ? 0L : version.getTime();
    }

    public String substituteVariables(String template, Map<String, String> variables) {
        String result = template;
        for (Map.Entry<String, String> entry : variables.entrySet()) {
            result = result.replace("{" + entry.getKey() + "}", StrUtil.blankToDefault(entry.getValue(), ""));
        }
        return result;
    }

    public List<String> chunkContent(String content, int chunkSize) {
        if (StrUtil.isBlank(content)) {
            return Collections.emptyList();
        }
        if (content.length() <= chunkSize) {
            return Collections.singletonList(content);
        }

        List<String> chunks = new ArrayList<>();
        int offset = 0;
        int length = content.length();

        while (offset < length) {
            if (offset + chunkSize >= length) {
                chunks.add(content.substring(offset).trim());
                break;
            }

            int end = offset + chunkSize;

            int boundary = findLastIndexOf(content, offset, end, "\n\n");
            if (boundary <= offset) {
                boundary = findLastIndexOf(content, offset, end, "\n");
            }
            if (boundary <= offset) {
                boundary = findLastSentenceEnd(content, offset, end);
            }
            if (boundary <= offset) {
                boundary = end;
            }

            String chunk = content.substring(offset, boundary).trim();
            if (!chunk.isEmpty()) {
                chunks.add(chunk);
            }
            offset = boundary;
            while (offset < length && Character.isWhitespace(content.charAt(offset))) {
                offset++;
            }
        }

        return chunks;
    }

    private int findLastIndexOf(String content, int start, int end, String delimiter) {
        int idx = content.lastIndexOf(delimiter, end);
        if (idx > start) {
            return idx + delimiter.length();
        }
        return -1;
    }

    private int findLastSentenceEnd(String content, int start, int end) {
        for (int i = Math.min(end, content.length()) - 1; i > start; i--) {
            char c = content.charAt(i);
            if (c == '。' || c == '！' || c == '？' || c == '.' || c == '!' || c == '?') {
                return i + 1;
            }
        }
        return -1;
    }

    public String resolvePropVisualDescription(String name, String summary, String description) {
        String result = cleanPropText(description);
        if (StrUtil.isNotBlank(result)) {
            return result;
        }

        result = cleanPropText(summary);
        if (StrUtil.isNotBlank(result)) {
            return result;
        }

        return StrUtil.blankToDefault(name, "").trim();
    }

    private String cleanPropText(String text) {
        if (StrUtil.isBlank(text)) {
            return "";
        }
        String cleaned = text.trim();
        cleaned = PROP_SUFFIX_PATTERN.matcher(cleaned).replaceAll("");
        return cleaned.trim();
    }

    public List<String> parseAliases(String name, String aliasesName) {
        List<String> all = new ArrayList<>();
        all.add(name);
        if (StrUtil.isNotBlank(aliasesName)) {
            for (String alias : aliasesName.split("[,，/]")) {
                String trimmed = alias.trim();
                if (StrUtil.isNotBlank(trimmed)) {
                    all.add(trimmed);
                }
            }
        }
        return all;
    }

    public boolean matchesAnyAlias(
            String newName,
            List<String> newAliases,
            Set<String> existingNames,
            Map<String, List<String>> existingAliasMap) {
        if (existingNames.stream().anyMatch(n -> n.equalsIgnoreCase(newName))) {
            return true;
        }
        if (CollectionUtil.isNotEmpty(newAliases)) {
            for (String alias : newAliases) {
                if (existingNames.stream().anyMatch(n -> n.equalsIgnoreCase(alias))) {
                    return true;
                }
            }
        }
        for (List<String> aliases : existingAliasMap.values()) {
            for (String alias : aliases) {
                if (alias.equalsIgnoreCase(newName)) {
                    return true;
                }
            }
        }
        return false;
    }

    public void markScriptExtracted(Long projectId, Long episodeId, Long userId) {
        LambdaUpdateWrapper<RightHandComicScript> update = Wrappers.lambdaUpdate();
        update.eq(RightHandComicScript::getProjectId, projectId);
        if (Objects.nonNull(episodeId)) {
            update.eq(RightHandComicScript::getEpisodeId, episodeId);
        }
        update.eq(RightHandComicScript::getUserId, userId);
        update.eq(RightHandComicScript::getStatus, SCRIPT_STATUS_ACTIVE);
        update.eq(RightHandComicScript::getDelFlag, DEL_FLAG_NORMAL);
        update.set(RightHandComicScript::getIsExtracted, IS_EXTRACTED_YES);
        update.set(RightHandComicScript::getUpdateTime, DateUtils.getNowDate());
        update.set(RightHandComicScript::getUpdateBy, String.valueOf(userId));
        scriptService.update(update);
    }

    public String toJsonString(List<String> list) {
        try {
            return OBJECT_MAPPER.writeValueAsString(list);
        } catch (Exception e) {
            return null;
        }
    }
}
