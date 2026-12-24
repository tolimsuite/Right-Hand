package cn.tolim.righthand.application.core.prompt.service.impl;

import cn.tolim.righthand.application.core.platform.domain.RightHandPromptLib;
import cn.tolim.righthand.application.core.platform.mapper.RightHandPromptLibMapper;
import cn.tolim.righthand.application.core.prompt.vo.OfficialPromptImportResultVO;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class OfficialPromptPresetImportService {
    private static final Long OFFICIAL_USER_ID = 0L;

    private final RightHandPromptLibMapper rightHandPromptLibMapper;
    private final OfficialPromptPresetSqlParser sourceParser = new OfficialPromptPresetSqlParser();

    public OfficialPromptPresetImportService(RightHandPromptLibMapper rightHandPromptLibMapper) {
        this.rightHandPromptLibMapper = rightHandPromptLibMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public OfficialPromptImportResultVO importOfficialPresets() {
        List<RightHandPromptLib> presets = sourceParser.parseResource();
        Map<String, RightHandPromptLib> existingByMarker = loadExistingOfficialPresets();
        for (RightHandPromptLib preset : presets) {
            RightHandPromptLib existing = existingByMarker.get(preset.getCreateBy());
            if (existing != null && !OFFICIAL_USER_ID.equals(existing.getUserId())) {
                throw new ServiceException(Messages.get(
                        "error.application_core.prompt.service.impl.official_prompt_preset_import_service.3",
                        preset.getCreateBy()));
            }
        }

        int inserted = 0;
        int updated = 0;
        int unchanged = 0;
        for (RightHandPromptLib preset : presets) {
            RightHandPromptLib existing = existingByMarker.get(preset.getCreateBy());
            if (existing == null) {
                rightHandPromptLibMapper.insert(preset);
                inserted++;
            } else if (samePreset(existing, preset)) {
                unchanged++;
            } else {
                preset.setId(existing.getId());
                if (rightHandPromptLibMapper.updateOfficialPreset(preset) != 1) {
                    throw new ServiceException(Messages.get(
                            "error.application_core.prompt.service.impl.official_prompt_preset_import_service.4",
                            preset.getCreateBy()));
                }
                updated++;
            }
        }
        log.info(Messages.get(
                "log.application_core.prompt.service.impl.official_prompt_preset_import_service.1",
                presets.size(),
                inserted,
                updated,
                unchanged));
        return new OfficialPromptImportResultVO(presets.size(), inserted, updated, unchanged);
    }

    private Map<String, RightHandPromptLib> loadExistingOfficialPresets() {
        LambdaQueryWrapper<RightHandPromptLib> wrapper = Wrappers.lambdaQuery();
        wrapper.and(query -> query.likeRight(
                        RightHandPromptLib::getCreateBy, OfficialPromptPresetSqlParser.PRESET_MARKER_PREFIX)
                .or()
                .likeRight(RightHandPromptLib::getCreateBy, OfficialPromptPresetSqlParser.LEGACY_PRESET_MARKER_PREFIX));
        List<RightHandPromptLib> existing = rightHandPromptLibMapper.selectList(wrapper);
        Map<String, RightHandPromptLib> byMarker = new HashMap<>();
        for (RightHandPromptLib row : existing) {
            byMarker.put(row.getCreateBy(), row);
            if (row.getCreateBy() != null
                    && row.getCreateBy().startsWith(OfficialPromptPresetSqlParser.LEGACY_PRESET_MARKER_PREFIX)) {
                byMarker.put(
                        OfficialPromptPresetSqlParser.PRESET_MARKER_PREFIX
                                + row.getCreateBy()
                                        .substring(OfficialPromptPresetSqlParser.LEGACY_PRESET_MARKER_PREFIX.length()),
                        row);
            }
        }
        return byMarker;
    }

    private static boolean samePreset(RightHandPromptLib existing, RightHandPromptLib preset) {
        return Objects.equals(existing.getUserId(), preset.getUserId())
                && Objects.equals(existing.getPromptType(), preset.getPromptType())
                && Objects.equals(existing.getPromptName(), preset.getPromptName())
                && Objects.equals(existing.getPromptContent(), preset.getPromptContent())
                && Objects.equals(existing.getPromptContentEn(), preset.getPromptContentEn())
                && Objects.equals(existing.getCoverUrl(), preset.getCoverUrl())
                && Objects.equals(existing.getSortOrder(), preset.getSortOrder())
                && Objects.equals(existing.getVersion(), preset.getVersion())
                && Objects.equals(existing.getStatus(), preset.getStatus())
                && Objects.equals(existing.getDelFlag(), preset.getDelFlag())
                && Objects.equals(existing.getCreateBy(), preset.getCreateBy())
                && sameInstant(existing.getCreateTime(), preset.getCreateTime())
                && Objects.equals(existing.getUpdateBy(), preset.getUpdateBy())
                && sameInstant(existing.getUpdateTime(), preset.getUpdateTime())
                && Objects.equals(existing.getRemark(), preset.getRemark());
    }

    private static boolean sameInstant(Date left, Date right) {
        if (left == null || right == null) {
            return left == right;
        }
        return left.getTime() == right.getTime();
    }
}
