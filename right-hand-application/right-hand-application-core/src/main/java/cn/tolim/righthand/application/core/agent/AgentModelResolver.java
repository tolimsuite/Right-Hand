package cn.tolim.righthand.application.core.agent;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONException;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class AgentModelResolver {
    private static final String CONFIG_CATEGORY = "agent_model";

    private static final String CONFIG_KEY_SUFFIX = "_model_code";

    private static final String DEFAULT_MODE = "economy";

    private static final String JSON_KEY_MODEL_CODE = "modelCode";

    private static final String JSON_KEY_DEFAULT_PARAMS = "defaultParams";

    @Autowired
    private IRightHandComicProjectService projectService;

    @Autowired
    private IRightHandConfigService rightHandConfigService;

    @Autowired
    private IAiModelConfigService aiModelConfigService;

    public String resolve(Long projectId, AgentScene scene) {
        return resolveDefault(projectId, scene).getModelCode();
    }

    public AgentModelDefault resolveDefault(Long projectId, AgentScene scene) {
        RightHandComicProject project = projectService.getOne(Wrappers.<RightHandComicProject>lambdaQuery()
                .select(RightHandComicProject::getId, RightHandComicProject::getDefaultGenMode)
                .eq(RightHandComicProject::getId, projectId));
        if (Objects.isNull(project)) {
            log.info("Agent模型解析失败, 项目不存在: projectId={}", projectId);
            throw new RuntimeException("项目不存在");
        }

        String mode = StrUtil.blankToDefault(project.getDefaultGenMode(), DEFAULT_MODE);

        String primaryKey = scene.getModelType() + "_" + mode + CONFIG_KEY_SUFFIX;
        AgentModelDefault resolved = readConfigSafely(primaryKey);

        String legacyKey = scene.getKey() + "_" + mode + CONFIG_KEY_SUFFIX;
        if (resolved == null || StrUtil.isBlank(resolved.getModelCode())) {
            AgentModelDefault legacy = readConfigSafely(legacyKey);
            if (legacy != null && StrUtil.isNotBlank(legacy.getModelCode())) {
                log.info("Agent模型解析: 主key未配置, 走旧key兜底, primaryKey={}, legacyKey={}", primaryKey, legacyKey);
                resolved = legacy;
            }
        }

        if (resolved == null || StrUtil.isBlank(resolved.getModelCode())) {
            log.error("Agent模型解析失败, 主key与旧key均未配置: primaryKey={}, legacyKey={}", primaryKey, legacyKey);
            throw new RuntimeException("模型未配置");
        }

        String modelCode = resolved.getModelCode();

        AiModelConfigVo modelConfig = aiModelConfigService.selectByModelCode(modelCode);
        if (Objects.isNull(modelConfig)) {
            log.error("Agent模型解析失败, 模型不存在或不可用: modelCode={}", modelCode);
            throw new RuntimeException("模型不可用");
        }

        if (!Objects.equals(scene.getModelType(), modelConfig.getModelType())) {
            log.error(
                    "Agent模型解析失败, 模型类型不匹配: scene={}, expectedType={}, actualType={}, modelCode={}",
                    scene.getKey(),
                    scene.getModelType(),
                    modelConfig.getModelType(),
                    modelCode);
            throw new RuntimeException("模型配置错误");
        }

        if ((Objects.equals("image", scene.getModelType()) || Objects.equals("video", scene.getModelType()))
                && !Boolean.TRUE.equals(modelConfig.getSupportsImageInput())) {
            log.error(
                    "Agent模型解析失败, 该分类默认模型必须支持图生图/图生视频: scene={}, modelCode={}, supportsImageInput={}",
                    scene.getKey(),
                    modelCode,
                    modelConfig.getSupportsImageInput());
            throw new RuntimeException("模型配置错误");
        }

        log.info(
                "Agent模型解析: projectId={}, scene={}, mode={}, modelCode={}, defaultParams={}",
                projectId,
                scene.getKey(),
                mode,
                modelCode,
                resolved.getDefaultParams());
        return resolved;
    }

    private static final String CONFIG_NOT_CONFIGURED_MARKER = "未配置";

    private AgentModelDefault readConfigSafely(String configKey) {
        String raw;
        try {
            raw = rightHandConfigService.getConfigValue(CONFIG_CATEGORY, configKey);
        } catch (RuntimeException e) {
            String msg = e.getMessage();
            if (msg != null && msg.contains(CONFIG_NOT_CONFIGURED_MARKER)) {
                log.info("right_hand_config 未配置: category={}, configKey={}", CONFIG_CATEGORY, configKey);
                return null;
            }
            log.error(
                    "right_hand_config 读取失败, 非'未配置'异常: category={}, configKey={}, err={}",
                    CONFIG_CATEGORY,
                    configKey,
                    msg);
            throw e;
        }
        return parseConfigValue(raw);
    }

    public static AgentModelDefault parseConfigValue(String raw) {
        if (StrUtil.isBlank(raw)) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.startsWith("{")) {
            try {
                JSONObject obj = JSONUtil.parseObj(trimmed);
                String modelCode = obj.getStr(JSON_KEY_MODEL_CODE);
                Map<String, Object> defaultParams = new LinkedHashMap<>();
                JSONObject paramsObj = obj.getJSONObject(JSON_KEY_DEFAULT_PARAMS);
                if (paramsObj != null) {
                    for (String key : paramsObj.keySet()) {
                        Object value = paramsObj.get(key);
                        if (value != null) {
                            defaultParams.put(key, value);
                        }
                    }
                }
                if (StrUtil.isBlank(modelCode)) {
                    return null;
                }
                return new AgentModelDefault(modelCode, defaultParams);
            } catch (JSONException e) {
                log.error(
                        "right_hand_config agent_model JSON 解析失败, 回退按纯 modelCode 处理: configLen={}, err={}",
                        StrUtil.length(trimmed),
                        e.getMessage());
            }
        }
        return new AgentModelDefault(trimmed);
    }
}
