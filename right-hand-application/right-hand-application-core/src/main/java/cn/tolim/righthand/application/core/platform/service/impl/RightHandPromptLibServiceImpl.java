package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandPromptLib;
import cn.tolim.righthand.application.core.platform.domain.dto.SystemPromptUpdateRequest;
import cn.tolim.righthand.application.core.platform.domain.vo.PromptVersionCheckVO;
import cn.tolim.righthand.application.core.platform.domain.vo.PromptVersionItemVO;
import cn.tolim.righthand.application.core.platform.mapper.RightHandPromptLibMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandPromptLibService;
import cn.tolim.righthand.communal.config.RightHandAppConfig;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class RightHandPromptLibServiceImpl extends ServiceImpl<RightHandPromptLibMapper, RightHandPromptLib>
        implements IRightHandPromptLibService {
    @Autowired
    private RightHandPromptLibMapper rightHandPromptLibMapper;

    private static final Set<String> ALLOWED_PROMPT_TYPES =
            new HashSet<>(Arrays.asList("main_business_prompt", "main_teacher_prompt"));

    private static final String PROMPT_LIB_DIR = "lib/prompts";

    @Override
    public RightHandPromptLib selectRightHandPromptLibById(Long id) {
        return this.getById(id);
    }

    @Override
    public List<RightHandPromptLib> selectRightHandPromptLibList(RightHandPromptLib rightHandPromptLib) {
        LambdaQueryWrapper<RightHandPromptLib> wrapper = Wrappers.lambdaQuery();
        if (rightHandPromptLib != null) {
            if (rightHandPromptLib.getUserId() != null) {
                wrapper.eq(RightHandPromptLib::getUserId, rightHandPromptLib.getUserId());
            }
            if (StrUtil.isNotBlank(rightHandPromptLib.getPromptType())) {
                wrapper.eq(RightHandPromptLib::getPromptType, rightHandPromptLib.getPromptType());
            }
            if (StrUtil.isNotBlank(rightHandPromptLib.getPromptName())) {
                wrapper.like(RightHandPromptLib::getPromptName, rightHandPromptLib.getPromptName());
            }
            if (StrUtil.isNotBlank(rightHandPromptLib.getStatus())) {
                wrapper.eq(RightHandPromptLib::getStatus, rightHandPromptLib.getStatus());
            }
            if (rightHandPromptLib.getVersion() != null) {
                wrapper.eq(RightHandPromptLib::getVersion, rightHandPromptLib.getVersion());
            }
            if (StrUtil.isNotBlank(rightHandPromptLib.getRemark())) {
                wrapper.like(RightHandPromptLib::getRemark, rightHandPromptLib.getRemark());
            }
        }
        wrapper.orderByAsc(RightHandPromptLib::getSortOrder).orderByDesc(RightHandPromptLib::getId);
        return this.list(wrapper);
    }

    @Override
    public int insertRightHandPromptLib(RightHandPromptLib rightHandPromptLib) {
        rightHandPromptLib.setCreateTime(DateUtils.getNowDate());
        return this.save(rightHandPromptLib) ? 1 : 0;
    }

    @Override
    public int updateRightHandPromptLib(RightHandPromptLib rightHandPromptLib) {
        rightHandPromptLib.setUpdateTime(DateUtils.getNowDate());
        return this.updateById(rightHandPromptLib) ? 1 : 0;
    }

    @Override
    public int deleteRightHandPromptLibByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        return this.removeByIds(Arrays.asList(ids)) ? 1 : 0;
    }

    @Override
    public int deleteRightHandPromptLibById(Long id) {
        if (id == null) {
            return 0;
        }
        return this.removeById(id) ? 1 : 0;
    }

    @Override
    public List<RightHandPromptLib> selectSystemPromptList(String promptType) {
        LambdaQueryWrapper<RightHandPromptLib> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandPromptLib::getDelFlag, "0");
        wrapper.in(RightHandPromptLib::getPromptType, "main_business_prompt", "main_teacher_prompt");
        if (StrUtil.isNotBlank(promptType)) {
            wrapper.eq(RightHandPromptLib::getPromptType, promptType);
        }
        wrapper.orderByAsc(RightHandPromptLib::getPromptType);
        wrapper.orderByAsc(RightHandPromptLib::getSortOrder);
        return this.list(wrapper);
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public RightHandPromptLib updateSystemPrompt(SystemPromptUpdateRequest request) {
        RightHandPromptLib existing = this.getById(request.getId());
        if (existing == null || "1".equals(existing.getDelFlag())) {
            throw new RuntimeException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_prompt_lib_service_impl.1"));
        }
        if (!ALLOWED_PROMPT_TYPES.contains(existing.getPromptType())) {
            throw new RuntimeException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_prompt_lib_service_impl.2"));
        }

        LambdaUpdateWrapper<RightHandPromptLib> updateWrapper = Wrappers.lambdaUpdate();
        updateWrapper.eq(RightHandPromptLib::getId, request.getId());

        if (request.getPromptName() != null) {
            updateWrapper.set(RightHandPromptLib::getPromptName, request.getPromptName());
        }
        if (request.getPromptContent() != null) {
            updateWrapper.set(RightHandPromptLib::getPromptContent, request.getPromptContent());
        }
        if (request.getPromptContentEn() != null) {
            updateWrapper.set(RightHandPromptLib::getPromptContentEn, request.getPromptContentEn());
        }
        if (request.getVersion() != null) {
            updateWrapper.set(RightHandPromptLib::getVersion, request.getVersion());
        }
        if (request.getSortOrder() != null) {
            updateWrapper.set(RightHandPromptLib::getSortOrder, request.getSortOrder());
        }
        if (request.getStatus() != null) {
            updateWrapper.set(RightHandPromptLib::getStatus, request.getStatus());
        }
        updateWrapper.set(RightHandPromptLib::getUpdateTime, DateUtils.getNowDate());

        this.update(updateWrapper);

        RightHandPromptLib updated = this.getById(request.getId());

        String remark = existing.getRemark();
        if (StrUtil.isNotBlank(remark)) {
            String basePath = RightHandAppConfig.getProfile() + "/" + PROMPT_LIB_DIR;
            try {
                FileUtil.mkdir(basePath);
                String zhContent = updated.getPromptContent();
                File zhFile = new File(basePath + "/" + remark + "_zh.txt");
                if (StrUtil.isNotBlank(zhContent)) {
                    FileUtil.writeString(zhContent, zhFile, StandardCharsets.UTF_8);
                } else {
                    FileUtil.writeString("", zhFile, StandardCharsets.UTF_8);
                }
                String enContent = updated.getPromptContentEn();
                File enFile = new File(basePath + "/" + remark + "_en.txt");
                if (StrUtil.isNotBlank(enContent)) {
                    FileUtil.writeString(enContent, enFile, StandardCharsets.UTF_8);
                } else {
                    FileUtil.writeString("", enFile, StandardCharsets.UTF_8);
                }
                log.info(Messages.get(
                        "log.application_core.platform.service.impl.right_hand_prompt_lib_service_impl.1",
                        remark,
                        zhFile.getAbsolutePath(),
                        enFile.getAbsolutePath()));
            } catch (Exception e) {
                log.error(
                        Messages.get(
                                "log.application_core.platform.service.impl.right_hand_prompt_lib_service_impl.2",
                                remark,
                                e.getMessage()),
                        e);
                throw new RuntimeException(Messages.get(
                        "error.application_core.platform.service.impl.right_hand_prompt_lib_service_impl.3"));
            }
        }

        return updated;
    }

    private static final Map<String, Integer> REMOTE_VERSION_MAP = new HashMap<>();

    static {
        REMOTE_VERSION_MAP.put("right_hand_persona_blueprint", 200);
        REMOTE_VERSION_MAP.put("right_hand_vision_to_persona", 150);
        REMOTE_VERSION_MAP.put("right_hand_dubbing_analyzer", 120);
        REMOTE_VERSION_MAP.put("right_hand_shot_editor", 180);
        REMOTE_VERSION_MAP.put("right_hand_shot_renderer", 160);
        REMOTE_VERSION_MAP.put("right_hand_prop_extractor", 110);
        REMOTE_VERSION_MAP.put("right_hand_scene_extractor", 130);
        REMOTE_VERSION_MAP.put("right_hand_script_formatter", 140);
        REMOTE_VERSION_MAP.put("right_hand_prop_updater", 170);
        REMOTE_VERSION_MAP.put("right_hand_scene_remaker", 190);
        REMOTE_VERSION_MAP.put("right_hand_scene_modifier", 100);
        REMOTE_VERSION_MAP.put("right_hand_scene_updater", 115);
        REMOTE_VERSION_MAP.put("right_hand_scene_builder", 125);
        REMOTE_VERSION_MAP.put("right_hand_prompt_tuner", 135);
        REMOTE_VERSION_MAP.put("right_hand_drama_chunker", 145);
        REMOTE_VERSION_MAP.put("right_hand_persona_remaker", 155);
        REMOTE_VERSION_MAP.put("right_hand_persona_modifier", 165);
        REMOTE_VERSION_MAP.put("right_hand_persona_updater", 175);
        REMOTE_VERSION_MAP.put("right_hand_persona_builder", 185);
        REMOTE_VERSION_MAP.put("right_hand_script_expander", 195);
        REMOTE_VERSION_MAP.put("right_hand_board_planner", 105);
        REMOTE_VERSION_MAP.put("right_hand_board_inserter", 108);
        REMOTE_VERSION_MAP.put("right_hand_board_detailer", 112);
        REMOTE_VERSION_MAP.put("right_hand_cam_variant_gen", 118);
        REMOTE_VERSION_MAP.put("right_hand_cam_variant_eval", 122);
        REMOTE_VERSION_MAP.put("right_hand_clip_segmenter", 128);
        REMOTE_VERSION_MAP.put("right_hand_dp_director", 132);
        REMOTE_VERSION_MAP.put("right_hand_visual_stylist", 138);
        REMOTE_VERSION_MAP.put("right_hand_casting_director", 142);
        REMOTE_VERSION_MAP.put("right_hand_acting_coach", 148);
        REMOTE_VERSION_MAP.put("right_hand_sys_tutorial", 300);
        REMOTE_VERSION_MAP.put("right_hand_sys_api_router", 250);
    }

    @Override
    public List<PromptVersionCheckVO> checkSystemPromptUpdate() {
        List<RightHandPromptLib> list = this.selectSystemPromptList(null);
        List<PromptVersionCheckVO> result = new ArrayList<>();

        for (RightHandPromptLib item : list) {
            String remark = item.getRemark();
            Integer currentVersion = item.getVersion() != null ? item.getVersion() : 100;
            Integer remoteVersion = REMOTE_VERSION_MAP.getOrDefault(remark, currentVersion);

            String status;
            if (currentVersion.equals(remoteVersion)) {
                status = "latest";
            } else if (currentVersion < remoteVersion) {
                status = "need_update";
            } else {
                status = "version_error";
            }

            result.add(PromptVersionCheckVO.builder()
                    .remark(remark)
                    .latestVersion(remoteVersion)
                    .currentVersion(currentVersion)
                    .status(status)
                    .build());
        }
        return result;
    }

    @Override
    public List<PromptVersionItemVO> getPromptVersionsByRemark(String remark) {
        Integer latestVersion = REMOTE_VERSION_MAP.getOrDefault(remark, 100);
        List<PromptVersionItemVO> versions = new ArrayList<>();

        versions.add(PromptVersionItemVO.builder()
                .version(latestVersion)
                .description("最新版本")
                .publishTime("2026-04-01 10:00:00")
                .build());

        if (latestVersion > 150) {
            versions.add(PromptVersionItemVO.builder()
                    .version(latestVersion - 50)
                    .description("上一版本")
                    .publishTime("2026-03-15 10:00:00")
                    .build());
        }
        if (latestVersion > 200) {
            versions.add(PromptVersionItemVO.builder()
                    .version(latestVersion - 100)
                    .description("更早版本")
                    .publishTime("2026-03-01 10:00:00")
                    .build());
        }

        return versions;
    }

    @Override
    public RightHandPromptLib pullSystemPromptUpdate(String remark) {
        if (StrUtil.isBlank(remark)) {
            throw new RuntimeException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_prompt_lib_service_impl.4"));
        }

        LambdaQueryWrapper<RightHandPromptLib> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandPromptLib::getRemark, remark);
        wrapper.eq(RightHandPromptLib::getDelFlag, "0");
        wrapper.last("LIMIT 1");
        RightHandPromptLib existing = this.list(wrapper).stream().findFirst().orElse(null);
        if (existing == null) {
            throw new RuntimeException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_prompt_lib_service_impl.5"));
        }
        if (!ALLOWED_PROMPT_TYPES.contains(existing.getPromptType())) {
            throw new RuntimeException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_prompt_lib_service_impl.6"));
        }

        Integer remoteVersion = REMOTE_VERSION_MAP.get(remark);
        if (remoteVersion == null) {
            throw new RuntimeException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_prompt_lib_service_impl.7"));
        }

        Integer currentVersion = existing.getVersion() != null ? existing.getVersion() : 100;
        if (currentVersion.equals(remoteVersion)) {
            throw new RuntimeException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_prompt_lib_service_impl.8"));
        }

        LambdaUpdateWrapper<RightHandPromptLib> updateWrapper = Wrappers.lambdaUpdate();
        updateWrapper.eq(RightHandPromptLib::getId, existing.getId());
        updateWrapper.set(RightHandPromptLib::getVersion, remoteVersion);
        updateWrapper.set(RightHandPromptLib::getUpdateTime, DateUtils.getNowDate());
        this.update(updateWrapper);

        String basePath = RightHandAppConfig.getProfile() + "/" + PROMPT_LIB_DIR;
        new File(basePath + "/" + remark + "_zh.txt").delete();
        new File(basePath + "/" + remark + "_en.txt").delete();
        log.info(Messages.get(
                "log.application_core.platform.service.impl.right_hand_prompt_lib_service_impl.3",
                remark,
                currentVersion,
                remoteVersion));

        return this.getById(existing.getId());
    }
}
