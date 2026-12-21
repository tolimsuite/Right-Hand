package cn.tolim.righthand.application.core.billing.service;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class BillingRecordMetadataService {
    private static final String DEFAULT_PROJECT_NAME = "未命名项目";

    private final IRightHandComicProjectService projectService;

    public String buildExtractBizName(RightHandExtractTask task, boolean resume) {
        if (Objects.isNull(task)) {
            return resume ? "AI任务续生" : "AI任务生成";
        }
        String operation = resolveExtractOperation(task);
        if (resume) {
            operation = operation + "续生";
        }
        return buildProjectBizName(task.getProjectId(), operation);
    }

    public String buildMediaBizName(RightHandMediaTask task) {
        if (Objects.isNull(task)) {
            return "媒体生成";
        }
        String operation = resolveOperation(task.getBizTaskType(), task.getMediaType());
        return buildProjectBizName(task.getProjectId(), operation);
    }

    public String buildProjectBizName(Long projectId, String operation) {
        String projectName = resolveProjectName(projectId);
        return projectName + "："
                + StrUtil.blankToDefault(
                        operation,
                        Messages.get("error.application_core.billing.service.billing_record_metadata_service.1"));
    }

    public String resolveExtractModelCodes(RightHandExtractTask task) {
        if (Objects.isNull(task)) {
            return null;
        }
        Set<String> modelCodes = new LinkedHashSet<>();
        if (StrUtil.isNotBlank(task.getInputSnapshot()) && JSONUtil.isTypeJSON(task.getInputSnapshot())) {
            try {
                JSONObject snapshot = JSONUtil.parseObj(task.getInputSnapshot());
                Object modelCodesValue = snapshot.get("modelCodes");
                if (modelCodesValue instanceof JSONObject modelCodesJson) {
                    for (String key : modelCodesJson.keySet()) {
                        addModelCode(modelCodes, modelCodesJson.getStr(key));
                    }
                } else if (modelCodesValue instanceof Map<?, ?> modelCodeMap) {
                    for (Object value : modelCodeMap.values()) {
                        addModelCode(modelCodes, Objects.toString(value, null));
                    }
                }
                addModelCode(modelCodes, snapshot.getStr("modelCode"));
            } catch (Exception ignored) {
            }
        }
        addModelCode(modelCodes, task.getModelCode());
        return CollectionUtil.isEmpty(modelCodes) ? null : String.join(",", modelCodes);
    }

    private String resolveExtractOperation(RightHandExtractTask task) {
        String taskType = task.getTaskType();
        if (Objects.equals("asset_extract", taskType)) {
            List<String> extractTypes = readStringList(task.getInputSnapshot(), "extractTypes");
            List<String> names = new ArrayList<>();
            if (extractTypes.contains("character")) {
                names.add("角色");
            }
            if (extractTypes.contains("scene")) {
                names.add("场景");
            }
            if (extractTypes.contains("prop")) {
                names.add("道具");
            }
            return CollectionUtil.isEmpty(names) ? "资产提取" : String.join("/", names) + "提取";
        }
        String operation = resolveOperation(taskType, null);
        if (Objects.equals("storyboard_image_prompt_batch", taskType)
                || Objects.equals("storyboard_video_prompt_batch", taskType)) {
            int count = resolveTaskCount(task);
            if (count > 0) {
                operation = operation + "（" + count + "个分镜）";
            }
        }
        return operation;
    }

    private String resolveOperation(String taskType, String mediaType) {
        if (StrUtil.isNotBlank(taskType)) {
            return switch (taskType) {
                case "storyboard_script", "storyboard_script_batch" -> "分镜脚本生成";
                case "storyboard_image_prompt", "storyboard_image_prompt_batch" -> "分镜图片提示词生成";
                case "storyboard_video_prompt", "storyboard_video_prompt_batch" -> "分镜视频提示词生成";
                case "storyboard_image_generate" -> "分镜图片生成";
                case "storyboard_video_generate" -> "分镜视频生成";
                case "storyboard_edit_image" -> "分镜图片编辑";
                case "storyboard_image_upscale", "image_upscale" -> "图片高清";
                case "storyboard_multi_view_image", "form_multi_view" -> "多视图图片生成";
                case "storyboard_multi_grid_image" -> "多宫格图片生成";
                case "form_generate" -> "形态提示词生成";
                case "form_generate_batch" -> "形态提示词批量生成";
                case "form_image", "form_image_batch" -> "形态图片生成";
                case "form_card_image", "form_card_image_batch" -> "形态卡图片生成";
                case "form_edit_chat" -> "形态图片编辑";
                case "audio_record" -> "分镜配音";
                case "lip_sync_record" -> "对口型生成";
                case "extract" -> "资产提取";
                default -> fallbackMediaOperation(mediaType);
            };
        }
        return fallbackMediaOperation(mediaType);
    }

    private String fallbackMediaOperation(String mediaType) {
        if ("IMAGE".equalsIgnoreCase(mediaType)) {
            return "图片生成";
        }
        if ("VIDEO".equalsIgnoreCase(mediaType)) {
            return "视频生成";
        }
        if ("AUDIO".equalsIgnoreCase(mediaType)) {
            return "配音生成";
        }
        if ("TEXT".equalsIgnoreCase(mediaType)) {
            return "文本生成";
        }
        return "AI生成";
    }

    private int resolveTaskCount(RightHandExtractTask task) {
        List<String> storyboardIds = readStringList(task.getInputSnapshot(), "storyboardIds");
        if (CollectionUtil.isNotEmpty(storyboardIds)) {
            return storyboardIds.size();
        }
        return Objects.isNull(task.getTotalCount()) ? 0 : task.getTotalCount();
    }

    private List<String> readStringList(String json, String fieldName) {
        List<String> values = new ArrayList<>();
        if (StrUtil.isBlank(json) || !JSONUtil.isTypeJSON(json)) {
            return values;
        }
        try {
            JSONArray array = JSONUtil.parseObj(json).getJSONArray(fieldName);
            if (Objects.nonNull(array)) {
                for (Object value : array) {
                    if (Objects.nonNull(value)) {
                        values.add(value.toString());
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return values;
    }

    private String resolveProjectName(Long projectId) {
        if (Objects.isNull(projectId)) {
            return DEFAULT_PROJECT_NAME;
        }
        RightHandComicProject project = projectService
                .list(Wrappers.<RightHandComicProject>lambdaQuery()
                        .eq(RightHandComicProject::getId, projectId)
                        .select(RightHandComicProject::getId, RightHandComicProject::getProjectName)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(project) || StrUtil.isBlank(project.getProjectName())) {
            return "项目" + projectId;
        }
        return project.getProjectName().trim();
    }

    private void addModelCode(Set<String> modelCodes, String modelCode) {
        if (StrUtil.isNotBlank(modelCode)) {
            modelCodes.add(modelCode.trim());
        }
    }
}
