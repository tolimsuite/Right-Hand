package cn.tolim.righthand.application.core.prompt.service.impl;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.enums.AspectRatioEnum;
import cn.tolim.righthand.application.core.enums.AssetSourceTypeEnum;
import cn.tolim.righthand.application.core.enums.AssetTypeEnum;
import cn.tolim.righthand.application.core.enums.AudioSourceEnum;
import cn.tolim.righthand.application.core.enums.CommonEnableStatusEnum;
import cn.tolim.righthand.application.core.enums.CommonYesNoEnum;
import cn.tolim.righthand.application.core.enums.CreationModeEnum;
import cn.tolim.righthand.application.core.enums.CreationStepEnum;
import cn.tolim.righthand.application.core.enums.EpisodeStatusEnum;
import cn.tolim.righthand.application.core.enums.GenModeEnum;
import cn.tolim.righthand.application.core.enums.GenResultTargetEnum;
import cn.tolim.righthand.application.core.enums.GenTypeEnum;
import cn.tolim.righthand.application.core.enums.GenerateModeEnum;
import cn.tolim.righthand.application.core.enums.MediaTypeEnum;
import cn.tolim.righthand.application.core.enums.ModelTypeEnum;
import cn.tolim.righthand.application.core.enums.ProductTypeEnum;
import cn.tolim.righthand.application.core.enums.ProjectStatusEnum;
import cn.tolim.righthand.application.core.enums.ProjectTypeEnum;
import cn.tolim.righthand.application.core.enums.PromptTypeEnum;
import cn.tolim.righthand.application.core.enums.ScriptStatusEnum;
import cn.tolim.righthand.application.core.enums.ScriptTypeEnum;
import cn.tolim.righthand.application.core.enums.VideoStyleTypeEnum;
import cn.tolim.righthand.application.core.platform.domain.RightHandPromptLib;
import cn.tolim.righthand.application.core.platform.domain.dto.PromptLibDataDTO;
import cn.tolim.righthand.application.core.platform.domain.dto.PromptLibQueryDTO;
import cn.tolim.righthand.application.core.platform.service.IRightHandPromptLibService;
import cn.tolim.righthand.application.core.prompt.dto.PromptFileQueryRequest;
import cn.tolim.righthand.application.core.prompt.dto.PromptLibCreateRequest;
import cn.tolim.righthand.application.core.prompt.dto.PromptLibQueryRequest;
import cn.tolim.righthand.application.core.prompt.dto.PromptLibUpdateRequest;
import cn.tolim.righthand.application.core.prompt.service.IPromptLibBusinessService;
import cn.tolim.righthand.application.core.prompt.vo.PromptFileContentVO;
import cn.tolim.righthand.communal.config.RightHandAppConfig;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.communal.utils.StringUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class PromptLibBusinessServiceImpl implements IPromptLibBusinessService, SmartInitializingSingleton {
    @Autowired
    private IRightHandPromptLibService rightHandPromptLibService;

    private void validatePromptType(String promptType) {
        if (StringUtils.isNotEmpty(promptType) && PromptTypeEnum.getByValue(promptType) == null) {
            log.info(Messages.get(
                    "log.application_core.prompt.service.impl.prompt_lib_business_service_impl.1", promptType));
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_comic_asset_service_impl.1"));
        }
    }

    @Override
    public List<RightHandPromptLib> selectPromptList(PromptLibQueryRequest request, Long userId) {
        LambdaQueryWrapper<RightHandPromptLib> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandPromptLib::getDelFlag, "0");
        wrapper.and(w -> w.eq(RightHandPromptLib::getUserId, userId)
                .or(o -> o.eq(RightHandPromptLib::getUserId, 0L).eq(RightHandPromptLib::getStatus, "0")));
        wrapper.eq(
                StringUtils.isNotEmpty(request.getPromptType()),
                RightHandPromptLib::getPromptType,
                request.getPromptType());
        wrapper.like(
                StringUtils.isNotEmpty(request.getPromptName()),
                RightHandPromptLib::getPromptName,
                request.getPromptName());
        wrapper.orderByDesc(RightHandPromptLib::getUserId);
        wrapper.orderByAsc(RightHandPromptLib::getSortOrder);
        return rightHandPromptLibService.list(wrapper);
    }

    @Override
    public RightHandPromptLib selectPromptDetail(Long id, Long userId) {
        LambdaQueryWrapper<RightHandPromptLib> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandPromptLib::getId, id);
        wrapper.eq(RightHandPromptLib::getDelFlag, "0");
        RightHandPromptLib prompt = rightHandPromptLibService.getOne(wrapper);
        if (prompt == null) {
            log.info(Messages.get(
                    "log.application_core.prompt.service.impl.prompt_lib_business_service_impl.2", id, userId));
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_prompt_lib_service_impl.1"));
        }
        if (prompt.getUserId() != null
                && prompt.getUserId() > 0
                && !prompt.getUserId().equals(userId)) {
            log.info(Messages.get(
                    "log.application_core.prompt.service.impl.prompt_lib_business_service_impl.3",
                    id,
                    prompt.getUserId(),
                    userId));
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_prompt_lib_service_impl.1"));
        }
        return prompt;
    }

    @Override
    public RightHandPromptLib createPrompt(PromptLibCreateRequest request, Long userId) {
        validatePromptType(request.getPromptType());

        RightHandPromptLib prompt = new RightHandPromptLib();
        prompt.setUserId(userId);
        prompt.setPromptType(request.getPromptType());
        prompt.setPromptName(request.getPromptName());
        prompt.setPromptContent(request.getPromptContent());
        prompt.setCoverUrl(request.getCoverUrl());
        prompt.setRemark(request.getRemark());
        prompt.setSortOrder(0L);
        prompt.setStatus("0");
        prompt.setDelFlag("0");
        prompt.setCreateBy(String.valueOf(userId));
        prompt.setCreateTime(DateUtils.getNowDate());
        rightHandPromptLibService.save(prompt);
        return prompt;
    }

    @Override
    public RightHandPromptLib updatePrompt(PromptLibUpdateRequest request, Long userId) {
        LambdaQueryWrapper<RightHandPromptLib> queryWrapper = Wrappers.lambdaQuery();
        queryWrapper.eq(RightHandPromptLib::getId, request.getId());
        queryWrapper.eq(RightHandPromptLib::getDelFlag, "0");
        RightHandPromptLib prompt = rightHandPromptLibService.getOne(queryWrapper);
        if (prompt == null) {
            log.info(Messages.get(
                    "log.application_core.prompt.service.impl.prompt_lib_business_service_impl.4",
                    request.getId(),
                    userId));
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_prompt_lib_service_impl.1"));
        }
        if (prompt.getUserId() != null && prompt.getUserId() == 0L) {
            log.info(Messages.get(
                    "log.application_core.prompt.service.impl.prompt_lib_business_service_impl.5",
                    request.getId(),
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.episode_final_video_download_service_impl.4"));
        }
        if (!prompt.getUserId().equals(userId)) {
            log.info(Messages.get(
                    "log.application_core.prompt.service.impl.prompt_lib_business_service_impl.6",
                    request.getId(),
                    prompt.getUserId(),
                    userId));
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_prompt_lib_service_impl.1"));
        }
        LambdaUpdateWrapper<RightHandPromptLib> updateWrapper = Wrappers.lambdaUpdate();
        updateWrapper.eq(RightHandPromptLib::getId, request.getId());
        updateWrapper.eq(RightHandPromptLib::getUserId, userId);
        updateWrapper.eq(RightHandPromptLib::getDelFlag, "0");
        if (request.getPromptName() != null) {
            if (StringUtils.isEmpty(request.getPromptName())
                    || request.getPromptName().length() > 100) {
                log.info(Messages.get(
                        "log.application_core.prompt.service.impl.prompt_lib_business_service_impl.7",
                        request.getId(),
                        request.getPromptName() == null
                                ? 0
                                : request.getPromptName().length()));
                throw new ServiceException(
                        Messages.get("error.application_core.prompt.service.impl.prompt_lib_business_service_impl.1"));
            }
            updateWrapper.set(RightHandPromptLib::getPromptName, request.getPromptName());
        }
        if (request.getPromptContent() != null) {
            updateWrapper.set(RightHandPromptLib::getPromptContent, request.getPromptContent());
        }
        if (request.getCoverUrl() != null) {
            updateWrapper.set(RightHandPromptLib::getCoverUrl, request.getCoverUrl());
        }
        if (request.getRemark() != null) {
            updateWrapper.set(RightHandPromptLib::getRemark, request.getRemark());
        }
        updateWrapper.set(RightHandPromptLib::getUpdateBy, String.valueOf(userId));
        updateWrapper.set(RightHandPromptLib::getUpdateTime, DateUtils.getNowDate());
        rightHandPromptLibService.update(updateWrapper);
        return rightHandPromptLibService.getById(request.getId());
    }

    @Override
    public int deletePrompt(Long id, Long userId) {
        LambdaQueryWrapper<RightHandPromptLib> queryWrapper = Wrappers.lambdaQuery();
        queryWrapper.eq(RightHandPromptLib::getId, id);
        queryWrapper.eq(RightHandPromptLib::getDelFlag, "0");
        RightHandPromptLib prompt = rightHandPromptLibService.getOne(queryWrapper);
        if (prompt == null) {
            log.info(Messages.get(
                    "log.application_core.prompt.service.impl.prompt_lib_business_service_impl.8", id, userId));
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_prompt_lib_service_impl.1"));
        }
        if (prompt.getUserId() != null && prompt.getUserId() == 0L) {
            log.info(Messages.get(
                    "log.application_core.prompt.service.impl.prompt_lib_business_service_impl.9", id, userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.episode_final_video_download_service_impl.4"));
        }
        if (!prompt.getUserId().equals(userId)) {
            log.info(Messages.get(
                    "log.application_core.prompt.service.impl.prompt_lib_business_service_impl.10",
                    id,
                    prompt.getUserId(),
                    userId));
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_prompt_lib_service_impl.1"));
        }
        LambdaUpdateWrapper<RightHandPromptLib> updateWrapper = Wrappers.lambdaUpdate();
        updateWrapper.eq(RightHandPromptLib::getId, id);
        updateWrapper.eq(RightHandPromptLib::getUserId, userId);
        updateWrapper.set(RightHandPromptLib::getDelFlag, "1");
        updateWrapper.set(RightHandPromptLib::getUpdateBy, String.valueOf(userId));
        updateWrapper.set(RightHandPromptLib::getUpdateTime, DateUtils.getNowDate());
        return rightHandPromptLibService.update(updateWrapper) ? 1 : 0;
    }

    @Override
    public PromptLibDataDTO getPromptLibData(PromptLibQueryDTO queryDTO) {
        PromptLibDataDTO result = new PromptLibDataDTO();
        List<PromptLibDataDTO.PromptLibItem> promptLibItems = new ArrayList<>();
        List<PromptLibDataDTO.EnumItem> enumItems = new ArrayList<>();

        String category = queryDTO != null ? queryDTO.getCategory() : null;

        if (StrUtil.isBlank(category) || "all".equalsIgnoreCase(category)) {
            promptLibItems = queryPromptLibData(null, queryDTO);
            enumItems = queryEnumData(null);
        } else {
            if (isEnumType(category)) {
                enumItems = queryEnumData(category);
            } else {
                promptLibItems = queryPromptLibData(category, queryDTO);
            }
        }

        result.setPromptLibList(promptLibItems);
        result.setEnumList(enumItems);

        log.info(Messages.get(
                "log.application_core.prompt.service.impl.prompt_lib_business_service_impl.11",
                category,
                promptLibItems.size(),
                enumItems.size()));
        return result;
    }

    private boolean isEnumType(String type) {
        if (StrUtil.isBlank(type)) {
            return false;
        }
        return type.endsWith("Enum");
    }

    private List<PromptLibDataDTO.PromptLibItem> queryPromptLibData(String promptType, PromptLibQueryDTO queryDTO) {
        LambdaQueryWrapper<RightHandPromptLib> queryWrapper = Wrappers.lambdaQuery();

        if (StrUtil.isNotBlank(promptType)) {
            if (!cn.tolim.righthand.application.core.prompt.constant.OfficialPromptCategory.isAllowed(promptType)) {
                return java.util.Collections.emptyList();
            }
            queryWrapper.eq(RightHandPromptLib::getPromptType, promptType);
        } else {
            queryWrapper.in(
                    RightHandPromptLib::getPromptType,
                    cn.tolim.righthand.application.core.prompt.constant.OfficialPromptCategory.codes());
        }

        queryWrapper.eq(RightHandPromptLib::getUserId, 0L);
        queryWrapper.eq(RightHandPromptLib::getStatus, "0");
        queryWrapper.eq(RightHandPromptLib::getDelFlag, "0");
        queryWrapper.orderByAsc(RightHandPromptLib::getSortOrder);

        List<RightHandPromptLib> promptLibList = rightHandPromptLibService.list(queryWrapper);

        return promptLibList.stream()
                .map(lib -> {
                    PromptLibDataDTO.PromptLibItem item = new PromptLibDataDTO.PromptLibItem();
                    item.setId(lib.getId());
                    item.setPromptType(lib.getPromptType());
                    item.setPromptName(lib.getPromptName());
                    item.setPromptContent(lib.getPromptContent());
                    item.setCoverUrl(lib.getCoverUrl());
                    item.setSortOrder(lib.getSortOrder());
                    item.setStatus(lib.getStatus());
                    return item;
                })
                .collect(Collectors.toList());
    }

    private List<PromptLibDataDTO.EnumItem> queryEnumData(String enumType) {
        List<PromptLibDataDTO.EnumItem> enumItems = new ArrayList<>();

        if (StrUtil.isNotBlank(enumType)) {
            switch (enumType) {
                case "PromptTypeEnum":
                    enumItems.addAll(convertToEnumItem(PromptTypeEnum.values(), "提示词分类"));
                    break;
                case "ModelTypeEnum":
                    enumItems.addAll(convertToEnumItem(ModelTypeEnum.values(), "AI模型分类"));
                    break;
                case "GenerateModeEnum":
                    enumItems.addAll(convertToEnumItem(GenerateModeEnum.values(), "AI模型生成模式"));
                    break;
                case "GenTypeEnum":
                    enumItems.addAll(convertToEnumItem(GenTypeEnum.values(), "生成类型"));
                    break;
                case "CreationModeEnum":
                    enumItems.addAll(convertToEnumItem(CreationModeEnum.values(), "创作模式"));
                    break;
                case "ProjectStatusEnum":
                    enumItems.addAll(convertToEnumItem(ProjectStatusEnum.values(), "项目状态"));
                    break;
                case "EpisodeStatusEnum":
                    enumItems.addAll(convertToEnumItem(EpisodeStatusEnum.values(), "剧集状态"));
                    break;
                case "ScriptStatusEnum":
                    enumItems.addAll(convertToEnumItem(ScriptStatusEnum.values(), "脚本状态"));
                    break;
                case "ScriptTypeEnum":
                    enumItems.addAll(convertToEnumItem(ScriptTypeEnum.values(), "脚本类型"));
                    break;
                case "VideoStyleTypeEnum":
                    enumItems.addAll(convertToEnumItem(VideoStyleTypeEnum.values(), "视频风格类型"));
                    break;
                case "GenModeEnum":
                    enumItems.addAll(convertToEnumItem(GenModeEnum.values(), "生成模式"));
                    break;
                case "ProjectTypeEnum":
                    enumItems.addAll(convertToEnumItem(ProjectTypeEnum.values(), "项目类型"));
                    break;
                case "AssetSourceTypeEnum":
                    enumItems.addAll(convertToEnumItem(AssetSourceTypeEnum.values(), "素材来源类型"));
                    break;
                case "AssetTypeEnum":
                    enumItems.addAll(convertToEnumItem(AssetTypeEnum.values(), "素材类型"));
                    break;
                case "AudioSourceEnum":
                    enumItems.addAll(convertToEnumItem(AudioSourceEnum.values(), "音频来源"));
                    break;
                case "MediaTypeEnum":
                    enumItems.addAll(convertToEnumItem(MediaTypeEnum.values(), "媒体类型"));
                    break;
                case "ProductTypeEnum":
                    enumItems.addAll(convertToEnumItem(ProductTypeEnum.values(), "产品类型"));
                    break;
                case "AspectRatioEnum":
                    enumItems.addAll(convertToEnumItem(AspectRatioEnum.values(), "宽高比"));
                    break;
                case "CreationStepEnum":
                    enumItems.addAll(convertToEnumItem(CreationStepEnum.values(), "创作步骤"));
                    break;
                case "GenResultTargetEnum":
                    enumItems.addAll(convertToEnumItem(GenResultTargetEnum.values(), "生成结果目标"));
                    break;
                case "CommonEnableStatusEnum":
                    enumItems.addAll(convertToEnumItem(CommonEnableStatusEnum.values(), "通用启用状态"));
                    break;
                case "CommonYesNoEnum":
                    enumItems.addAll(convertToEnumItem(CommonYesNoEnum.values(), "通用是否"));
                    break;
                default:
                    log.warn(Messages.get(
                            "log.application_core.prompt.service.impl.prompt_lib_business_service_impl.12", enumType));
            }
        } else {
            enumItems.addAll(convertToEnumItem(PromptTypeEnum.values(), "提示词分类"));
            enumItems.addAll(convertToEnumItem(ModelTypeEnum.values(), "AI模型分类"));
            enumItems.addAll(convertToEnumItem(GenerateModeEnum.values(), "AI模型生成模式"));
            enumItems.addAll(convertToEnumItem(GenTypeEnum.values(), "生成类型"));
            enumItems.addAll(convertToEnumItem(CreationModeEnum.values(), "创作模式"));
            enumItems.addAll(convertToEnumItem(ProjectStatusEnum.values(), "项目状态"));
            enumItems.addAll(convertToEnumItem(EpisodeStatusEnum.values(), "剧集状态"));
            enumItems.addAll(convertToEnumItem(ScriptStatusEnum.values(), "脚本状态"));
            enumItems.addAll(convertToEnumItem(ScriptTypeEnum.values(), "脚本类型"));
            enumItems.addAll(convertToEnumItem(VideoStyleTypeEnum.values(), "视频风格类型"));
            enumItems.addAll(convertToEnumItem(GenModeEnum.values(), "生成模式"));
            enumItems.addAll(convertToEnumItem(ProjectTypeEnum.values(), "项目类型"));
            enumItems.addAll(convertToEnumItem(AssetSourceTypeEnum.values(), "素材来源类型"));
            enumItems.addAll(convertToEnumItem(AssetTypeEnum.values(), "素材类型"));
            enumItems.addAll(convertToEnumItem(AudioSourceEnum.values(), "音频来源"));
            enumItems.addAll(convertToEnumItem(MediaTypeEnum.values(), "媒体类型"));
            enumItems.addAll(convertToEnumItem(ProductTypeEnum.values(), "产品类型"));
            enumItems.addAll(convertToEnumItem(AspectRatioEnum.values(), "宽高比"));
            enumItems.addAll(convertToEnumItem(CreationStepEnum.values(), "创作步骤"));
            enumItems.addAll(convertToEnumItem(GenResultTargetEnum.values(), "生成结果目标"));
            enumItems.addAll(convertToEnumItem(CommonEnableStatusEnum.values(), "通用启用状态"));
            enumItems.addAll(convertToEnumItem(CommonYesNoEnum.values(), "通用是否"));
        }

        return enumItems;
    }

    private <T extends Enum<T>> List<PromptLibDataDTO.EnumItem> convertToEnumItem(T[] enums, String category) {
        List<PromptLibDataDTO.EnumItem> items = new ArrayList<>();
        for (T enumItem : enums) {
            try {
                java.lang.reflect.Field valueField = enumItem.getClass().getDeclaredField("value");
                valueField.setAccessible(true);
                Object valueObj = valueField.get(enumItem);
                String value = String.valueOf(valueObj);

                java.lang.reflect.Field descField = enumItem.getClass().getDeclaredField("desc");
                descField.setAccessible(true);
                String desc = (String) descField.get(enumItem);

                PromptLibDataDTO.EnumItem item = new PromptLibDataDTO.EnumItem();
                item.setEnumType(enumItem.getClass().getSimpleName());
                item.setValue(value);
                item.setDesc(desc);
                item.setCategory(category);
                items.add(item);
            } catch (Exception e) {
                log.error(
                        Messages.get(
                                "log.application_core.prompt.service.impl.prompt_lib_business_service_impl.13",
                                enumItem.name()),
                        e);
            }
        }
        return items;
    }

    private static final Set<String> ALLOWED_PROMPT_TYPES =
            new HashSet<>(Arrays.asList("main_business_prompt", "main_teacher_prompt"));

    private static final String PROMPT_LIB_DIR = "lib/prompts";

    @Override
    public void afterSingletonsInstantiated() {
        Path cacheDirectory;
        try {
            cacheDirectory = resolvePromptCacheDirectory();
        } catch (RuntimeException e) {
            log.error(Messages.get(
                    "log.application_core.prompt.service.impl.prompt_lib_business_service_impl.14",
                    e.getClass().getSimpleName()));
            return;
        }
        if (Files.notExists(cacheDirectory)) {
            return;
        }
        try {
            Files.walkFileTree(cacheDirectory, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                    Files.deleteIfExists(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path directory, IOException exception) throws IOException {
                    if (exception != null) {
                        throw exception;
                    }
                    if (!directory.equals(cacheDirectory)) {
                        Files.deleteIfExists(directory);
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
            log.info(Messages.get(
                    "log.application_core.prompt.service.impl.prompt_lib_business_service_impl.15", cacheDirectory));
        } catch (IOException | RuntimeException e) {
            log.error(Messages.get(
                    "log.application_core.prompt.service.impl.prompt_lib_business_service_impl.16",
                    cacheDirectory,
                    e.getClass().getSimpleName()));
        }
    }

    @Override
    public PromptFileContentVO getPromptFileContent(PromptFileQueryRequest request) {
        String promptType = request.getPromptType();
        String remark = request.getRemark();
        String lang = request.getLang();

        if (!ALLOWED_PROMPT_TYPES.contains(promptType)) {
            throw new RuntimeException(
                    Messages.get("error.application_core.prompt.service.impl.prompt_lib_business_service_impl.2"));
        }

        if (StrUtil.isNotBlank(lang) && !"zh".equals(lang) && !"en".equals(lang)) {
            throw new RuntimeException(
                    Messages.get("error.application_core.prompt.service.impl.prompt_lib_business_service_impl.3"));
        }

        Path cacheDirectory = resolvePromptCacheDirectory();
        Path zhFile = resolvePromptCacheFile(cacheDirectory, remark, "zh");
        Path enFile = resolvePromptCacheFile(cacheDirectory, remark, "en");

        String zhContent = null;
        String enContent = null;

        boolean needZh = StrUtil.isBlank(lang) || "zh".equals(lang);
        boolean needEn = StrUtil.isBlank(lang) || "en".equals(lang);
        boolean zhExists = Files.isRegularFile(zhFile);
        boolean enExists = Files.isRegularFile(enFile);

        if ((!needZh || zhExists) && (!needEn || enExists)) {
            log.info(Messages.get("log.application_core.prompt.service.impl.prompt_lib_business_service_impl.17"));
            try {
                if (needZh) {
                    zhContent = FileUtil.readString(zhFile.toFile(), StandardCharsets.UTF_8);
                }
                if (needEn) {
                    enContent = FileUtil.readString(enFile.toFile(), StandardCharsets.UTF_8);
                }
                return PromptFileContentVO.builder()
                        .zhContent(zhContent)
                        .enContent(enContent)
                        .build();
            } catch (RuntimeException e) {
                log.warn(Messages.get(
                        "log.application_core.prompt.service.impl.prompt_lib_business_service_impl.18",
                        e.getClass().getSimpleName()));
            }
        }

        log.info(Messages.get(
                "log.application_core.prompt.service.impl.prompt_lib_business_service_impl.19", promptType, remark));

        LambdaQueryWrapper<RightHandPromptLib> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandPromptLib::getPromptType, promptType);
        wrapper.eq(RightHandPromptLib::getRemark, remark);
        wrapper.eq(RightHandPromptLib::getDelFlag, "0");
        wrapper.last("LIMIT 1");

        RightHandPromptLib promptLib =
                rightHandPromptLibService.list(wrapper).stream().findFirst().orElse(null);
        if (promptLib == null) {
            throw new RuntimeException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_prompt_lib_service_impl.5"));
        }

        FileUtil.mkdir(cacheDirectory.toFile());

        if (StrUtil.isNotBlank(promptLib.getPromptContent())) {
            FileUtil.writeString(promptLib.getPromptContent(), zhFile.toFile(), StandardCharsets.UTF_8);
            log.info(Messages.get(
                    "log.application_core.prompt.service.impl.prompt_lib_business_service_impl.20", zhFile));
        }
        if (StrUtil.isNotBlank(promptLib.getPromptContentEn())) {
            FileUtil.writeString(promptLib.getPromptContentEn(), enFile.toFile(), StandardCharsets.UTF_8);
            log.info(Messages.get(
                    "log.application_core.prompt.service.impl.prompt_lib_business_service_impl.21", enFile));
        }

        if (needZh) {
            zhContent = promptLib.getPromptContent();
        }
        if (needEn) {
            enContent = promptLib.getPromptContentEn();
        }
        return PromptFileContentVO.builder()
                .zhContent(zhContent)
                .enContent(enContent)
                .build();
    }

    private Path resolvePromptCacheDirectory() {
        String profile = RightHandAppConfig.getProfile();
        if (StrUtil.isBlank(profile)) {
            log.error(Messages.get("log.application_core.prompt.service.impl.prompt_lib_business_service_impl.22"));
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.media_task_archive_service.2"));
        }
        Path profileDirectory = Path.of(profile).toAbsolutePath().normalize();
        Path cacheDirectory = profileDirectory.resolve(PROMPT_LIB_DIR).normalize();
        if (!cacheDirectory.startsWith(profileDirectory) || cacheDirectory.equals(profileDirectory)) {
            log.error(Messages.get(
                    "log.application_core.prompt.service.impl.prompt_lib_business_service_impl.23",
                    profileDirectory,
                    cacheDirectory));
            throw new ServiceException(
                    Messages.get("error.application_core.prompt.service.impl.prompt_lib_business_service_impl.4"));
        }
        if (Files.isSymbolicLink(cacheDirectory)) {
            log.error(Messages.get(
                    "log.application_core.prompt.service.impl.prompt_lib_business_service_impl.24", cacheDirectory));
            throw new ServiceException(
                    Messages.get("error.application_core.prompt.service.impl.prompt_lib_business_service_impl.4"));
        }
        return cacheDirectory;
    }

    private Path resolvePromptCacheFile(Path cacheDirectory, String remark, String language) {
        if (StrUtil.isBlank(remark) || remark.indexOf('\0') >= 0) {
            log.info(Messages.get("log.application_core.prompt.service.impl.prompt_lib_business_service_impl.25"));
            throw new ServiceException(
                    Messages.get("error.application_core.prompt.service.impl.prompt_lib_business_service_impl.5"));
        }
        Path file = cacheDirectory.resolve(remark + "_" + language + ".txt").normalize();
        if (!Objects.equals(cacheDirectory, file.getParent())) {
            log.info(Messages.get(
                    "log.application_core.prompt.service.impl.prompt_lib_business_service_impl.26", remark));
            throw new ServiceException(
                    Messages.get("error.application_core.prompt.service.impl.prompt_lib_business_service_impl.5"));
        }
        if (Files.isSymbolicLink(file)) {
            log.info(Messages.get(
                    "log.application_core.prompt.service.impl.prompt_lib_business_service_impl.27", remark));
            throw new ServiceException(
                    Messages.get("error.application_core.prompt.service.impl.prompt_lib_business_service_impl.5"));
        }
        return file;
    }
}
