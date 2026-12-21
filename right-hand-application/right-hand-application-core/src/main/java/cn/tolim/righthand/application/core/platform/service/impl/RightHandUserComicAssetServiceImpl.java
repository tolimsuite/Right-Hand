package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandUserComicAsset;
import cn.tolim.righthand.application.core.platform.mapper.RightHandUserComicAssetMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandUserComicAssetService;
import cn.tolim.righthand.application.core.platform.util.HiddenStylePromptJsonUtils;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class RightHandUserComicAssetServiceImpl
        extends ServiceImpl<RightHandUserComicAssetMapper, RightHandUserComicAsset>
        implements IRightHandUserComicAssetService {
    private static final String ASSET_TYPE_STYLE = "style";

    @Autowired
    private RightHandUserComicAssetMapper rightHandUserComicAssetMapper;

    @Override
    public RightHandUserComicAsset selectRightHandUserComicAssetById(Long id) {
        return this.getById(id);
    }

    @Override
    public List<RightHandUserComicAsset> selectRightHandUserComicAssetList(
            RightHandUserComicAsset rightHandUserComicAsset) {
        LambdaQueryWrapper<RightHandUserComicAsset> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandUserComicAsset::getId,
                RightHandUserComicAsset::getUserId,
                RightHandUserComicAsset::getAssetType,
                RightHandUserComicAsset::getAssetName,
                RightHandUserComicAsset::getPersonalityDesc,
                RightHandUserComicAsset::getPromptText,
                RightHandUserComicAsset::getImageUrl,
                RightHandUserComicAsset::getSourceType,
                RightHandUserComicAsset::getSortOrder,
                RightHandUserComicAsset::getStatus,
                RightHandUserComicAsset::getDelFlag,
                RightHandUserComicAsset::getCreateTime,
                RightHandUserComicAsset::getCreateBy,
                RightHandUserComicAsset::getUpdateTime,
                RightHandUserComicAsset::getUpdateBy,
                RightHandUserComicAsset::getRemark);
        if (rightHandUserComicAsset != null) {
            if (rightHandUserComicAsset.getUserId() != null) {
                wrapper.eq(RightHandUserComicAsset::getUserId, rightHandUserComicAsset.getUserId());
            }
            if (StrUtil.isNotBlank(rightHandUserComicAsset.getAssetType())) {
                wrapper.eq(RightHandUserComicAsset::getAssetType, rightHandUserComicAsset.getAssetType());
            }
            if (StrUtil.isNotBlank(rightHandUserComicAsset.getAssetName())) {
                wrapper.like(RightHandUserComicAsset::getAssetName, rightHandUserComicAsset.getAssetName());
            }
            if (StrUtil.isNotBlank(rightHandUserComicAsset.getSourceType())) {
                wrapper.eq(RightHandUserComicAsset::getSourceType, rightHandUserComicAsset.getSourceType());
            }
            if (StrUtil.isNotBlank(rightHandUserComicAsset.getStatus())) {
                wrapper.eq(RightHandUserComicAsset::getStatus, rightHandUserComicAsset.getStatus());
            }
        }
        wrapper.orderByAsc(RightHandUserComicAsset::getSortOrder).orderByDesc(RightHandUserComicAsset::getId);
        return this.list(wrapper);
    }

    @Override
    public int insertRightHandUserComicAsset(RightHandUserComicAsset rightHandUserComicAsset) {
        if (Objects.equals(ASSET_TYPE_STYLE, rightHandUserComicAsset.getAssetType())) {
            validateStylePrompt(rightHandUserComicAsset.getPromptText(), rightHandUserComicAsset.getId());
            rightHandUserComicAsset.setHiddenStylePromptJson(synchronizeCharacterPrompt(
                    rightHandUserComicAsset.getHiddenStylePromptJson(),
                    rightHandUserComicAsset.getPromptText(),
                    rightHandUserComicAsset.getId()));
        } else {
            rightHandUserComicAsset.setHiddenStylePromptJson(normalizeHiddenStylePrompt(
                    rightHandUserComicAsset.getHiddenStylePromptJson(), rightHandUserComicAsset.getId()));
        }
        rightHandUserComicAsset.setCreateTime(DateUtils.getNowDate());
        return this.save(rightHandUserComicAsset) ? 1 : 0;
    }

    @Override
    public int updateRightHandUserComicAsset(RightHandUserComicAsset rightHandUserComicAsset) {
        RightHandUserComicAsset stored = this.list(Wrappers.<RightHandUserComicAsset>lambdaQuery()
                        .select(
                                RightHandUserComicAsset::getId, RightHandUserComicAsset::getAssetType,
                                RightHandUserComicAsset::getPromptText,
                                        RightHandUserComicAsset::getHiddenStylePromptJson)
                        .eq(RightHandUserComicAsset::getId, rightHandUserComicAsset.getId())
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        String effectiveType = StrUtil.isNotBlank(rightHandUserComicAsset.getAssetType())
                ? rightHandUserComicAsset.getAssetType()
                : Objects.nonNull(stored) ? stored.getAssetType() : null;
        if (Objects.equals(ASSET_TYPE_STYLE, effectiveType)) {
            String effectivePrompt = Objects.nonNull(rightHandUserComicAsset.getPromptText())
                    ? rightHandUserComicAsset.getPromptText()
                    : Objects.nonNull(stored) ? stored.getPromptText() : null;
            validateStylePrompt(effectivePrompt, rightHandUserComicAsset.getId());
            if (Objects.nonNull(rightHandUserComicAsset.getPromptText())
                    || Objects.nonNull(rightHandUserComicAsset.getHiddenStylePromptJson())) {
                String sourceJson = Objects.nonNull(rightHandUserComicAsset.getHiddenStylePromptJson())
                        ? rightHandUserComicAsset.getHiddenStylePromptJson()
                        : Objects.nonNull(stored) ? stored.getHiddenStylePromptJson() : null;
                rightHandUserComicAsset.setHiddenStylePromptJson(
                        synchronizeCharacterPrompt(sourceJson, effectivePrompt, rightHandUserComicAsset.getId()));
            }
        } else {
            rightHandUserComicAsset.setHiddenStylePromptJson(normalizeHiddenStylePrompt(
                    rightHandUserComicAsset.getHiddenStylePromptJson(), rightHandUserComicAsset.getId()));
        }
        rightHandUserComicAsset.setUpdateTime(DateUtils.getNowDate());
        return this.updateById(rightHandUserComicAsset) ? 1 : 0;
    }

    @Override
    public int deleteRightHandUserComicAssetByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        return this.removeByIds(Arrays.asList(ids)) ? 1 : 0;
    }

    @Override
    public int deleteRightHandUserComicAssetById(Long id) {
        if (id == null) {
            return 0;
        }
        return this.removeById(id) ? 1 : 0;
    }

    private String normalizeHiddenStylePrompt(String json, Long id) {
        try {
            return HiddenStylePromptJsonUtils.normalize(json);
        } catch (IllegalArgumentException e) {
            log.error(
                    Messages.get(
                            "log.application_core.platform.service.impl.right_hand_user_comic_asset_service_impl.1",
                            id),
                    e);
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_comic_asset_service_impl.6"));
        }
    }

    private String synchronizeCharacterPrompt(String json, String promptText, Long id) {
        try {
            return HiddenStylePromptJsonUtils.withCharacterPrompt(json, promptText);
        } catch (IllegalArgumentException e) {
            log.error(
                    Messages.get(
                            "log.application_core.platform.service.impl.right_hand_user_comic_asset_service_impl.1",
                            id),
                    e);
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_comic_asset_service_impl.6"));
        }
    }

    private void validateStylePrompt(String promptText, Long id) {
        if (StrUtil.isBlank(promptText)) {
            log.info(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_user_comic_asset_service_impl.2", id));
            throw new ServiceException(Messages.get(
                    "error.application_core.platform.service.impl.right_hand_user_comic_asset_service_impl.1"));
        }
    }
}
