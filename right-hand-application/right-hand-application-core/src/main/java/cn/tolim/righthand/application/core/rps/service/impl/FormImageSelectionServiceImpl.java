package cn.tolim.righthand.application.core.rps.service.impl;

import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneForm;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneFormImage;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormImageService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneService;
import cn.tolim.righthand.application.core.rps.service.IFormImageSelectionService;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.Date;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class FormImageSelectionServiceImpl implements IFormImageSelectionService {
    private static final String DEL_FLAG_NORMAL = "0";
    private static final String ASSET_TYPE_CHARACTER = "character";
    private static final String ASSET_TYPE_SCENE = "scene";
    private static final String ASSET_TYPE_PROP = "prop";

    @Autowired
    private IRightHandRolePropSceneFormImageService formImageService;

    @Autowired
    private IRightHandRolePropSceneFormService formService;

    @Autowired
    private IRightHandRolePropSceneService assetService;

    @Override
    @Transactional
    public void selectImage(Long imageId, Long userId) {
        RightHandRolePropSceneFormImage probe = requireImage(imageId, userId);
        RightHandRolePropSceneForm form = lockForm(probe.getFormId(), userId);
        RightHandRolePropSceneFormImage image = requireImageInForm(imageId, form.getId(), userId);
        RightHandRolePropScene asset = requireAsset(form, userId);
        validateAssetType(asset.getAssetType(), form.getId());

        Date now = DateUtils.getNowDate();
        if (isSinglePrimaryType(asset.getAssetType())) {
            clearSelectedImages(form.getId(), imageId, userId, now);
        }
        if (!Objects.equals(image.getIsUse(), 1)) {
            setImageSelection(imageId, form.getId(), userId, 1, now);
        }
        log.info(Messages.get(
                "log.application_core.rps.service.impl.form_image_selection_service_impl.1",
                imageId,
                form.getId(),
                asset.getAssetType()));
    }

    @Override
    @Transactional
    public void unselectImage(Long imageId, Long userId) {
        RightHandRolePropSceneFormImage probe = requireImage(imageId, userId);
        RightHandRolePropSceneForm form = lockForm(probe.getFormId(), userId);
        RightHandRolePropSceneFormImage image = requireImageInForm(imageId, form.getId(), userId);
        if (!Objects.equals(image.getIsUse(), 1)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.form_image_selection_service_impl.2",
                    imageId,
                    form.getId()));
            return;
        }

        long selectedCount = formImageService.count(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                .select(RightHandRolePropSceneFormImage::getId)
                .eq(RightHandRolePropSceneFormImage::getFormId, form.getId())
                .eq(RightHandRolePropSceneFormImage::getUserId, userId)
                .eq(RightHandRolePropSceneFormImage::getIsUse, 1)
                .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL));
        if (selectedCount <= 1L) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.form_image_selection_service_impl.3",
                    imageId,
                    form.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.form_image_selection_service_impl.1"));
        }

        setImageSelection(imageId, form.getId(), userId, 0, DateUtils.getNowDate());
        log.info(Messages.get(
                "log.application_core.rps.service.impl.form_image_selection_service_impl.4", imageId, form.getId()));
    }

    @Override
    @Transactional
    public void saveGeneratedImage(RightHandRolePropSceneFormImage image, Long userId, boolean sceneSelectedByDefault) {
        if (Objects.isNull(image) || Objects.isNull(image.getFormId()) || Objects.isNull(userId)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.form_image_selection_service_impl.5",
                    Objects.nonNull(image) ? image.getFormId() : null,
                    userId));
            throw new ServiceException(Messages.get("error.application_core.common.error.rule.error_rule_service.1"));
        }

        RightHandRolePropSceneForm form = lockForm(image.getFormId(), userId);
        RightHandRolePropScene asset = requireAsset(form, userId);
        validateAssetType(asset.getAssetType(), form.getId());
        validateGeneratedImageRelation(image, form, userId);

        boolean singlePrimary = isSinglePrimaryType(asset.getAssetType());
        boolean selected = singlePrimary || sceneSelectedByDefault;
        Date now = DateUtils.getNowDate();
        if (singlePrimary) {
            clearSelectedImages(form.getId(), null, userId, now);
        }

        image.setIsUse(selected ? 1 : 0);
        if (!formImageService.save(image)) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.form_image_selection_service_impl.6",
                    form.getId(),
                    userId,
                    asset.getAssetType()));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.form_image_selection_service_impl.2"));
        }
        log.info(Messages.get(
                "log.application_core.rps.service.impl.form_image_selection_service_impl.7",
                image.getId(),
                form.getId(),
                asset.getAssetType(),
                image.getIsUse()));
    }

    private RightHandRolePropSceneFormImage requireImage(Long imageId, Long userId) {
        if (Objects.isNull(imageId) || Objects.isNull(userId)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.form_image_selection_service_impl.8", imageId, userId));
            throw new ServiceException(Messages.get("error.application_core.common.error.rule.error_rule_service.1"));
        }
        RightHandRolePropSceneFormImage image = formImageService
                .list(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                        .select(
                                RightHandRolePropSceneFormImage::getId,
                                RightHandRolePropSceneFormImage::getFormId,
                                RightHandRolePropSceneFormImage::getIsUse)
                        .eq(RightHandRolePropSceneFormImage::getId, imageId)
                        .eq(RightHandRolePropSceneFormImage::getUserId, userId)
                        .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(image)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.form_image_selection_service_impl.9", imageId, userId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.59"));
        }
        return image;
    }

    private RightHandRolePropSceneForm lockForm(Long formId, Long userId) {
        RightHandRolePropSceneForm form = formService
                .list(Wrappers.<RightHandRolePropSceneForm>lambdaQuery()
                        .select(
                                RightHandRolePropSceneForm::getId,
                                RightHandRolePropSceneForm::getAssetId,
                                RightHandRolePropSceneForm::getProjectId,
                                RightHandRolePropSceneForm::getEpisodeId,
                                RightHandRolePropSceneForm::getUserId)
                        .eq(RightHandRolePropSceneForm::getId, formId)
                        .eq(RightHandRolePropSceneForm::getUserId, userId)
                        .eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1 FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(form)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.form_image_selection_service_impl.10", formId, userId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.44"));
        }
        return form;
    }

    private RightHandRolePropSceneFormImage requireImageInForm(Long imageId, Long formId, Long userId) {
        RightHandRolePropSceneFormImage image = formImageService
                .list(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                        .select(RightHandRolePropSceneFormImage::getId, RightHandRolePropSceneFormImage::getIsUse)
                        .eq(RightHandRolePropSceneFormImage::getId, imageId)
                        .eq(RightHandRolePropSceneFormImage::getFormId, formId)
                        .eq(RightHandRolePropSceneFormImage::getUserId, userId)
                        .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(image)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.form_image_selection_service_impl.11",
                    imageId,
                    formId,
                    userId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.59"));
        }
        return image;
    }

    private RightHandRolePropScene requireAsset(RightHandRolePropSceneForm form, Long userId) {
        RightHandRolePropScene asset = assetService
                .list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                        .select(RightHandRolePropScene::getId, RightHandRolePropScene::getAssetType)
                        .eq(RightHandRolePropScene::getId, form.getAssetId())
                        .eq(RightHandRolePropScene::getUserId, userId)
                        .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(asset)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.form_image_selection_service_impl.12",
                    form.getId(),
                    form.getAssetId(),
                    userId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.42"));
        }
        return asset;
    }

    private void validateGeneratedImageRelation(
            RightHandRolePropSceneFormImage image, RightHandRolePropSceneForm form, Long userId) {
        if (!Objects.equals(image.getAssetId(), form.getAssetId())
                || !Objects.equals(image.getProjectId(), form.getProjectId())
                || !Objects.equals(image.getEpisodeId(), form.getEpisodeId())
                || !Objects.equals(image.getUserId(), userId)) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.form_image_selection_service_impl.13",
                    form.getId(),
                    image.getAssetId(),
                    form.getAssetId(),
                    userId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.form_image_selection_service_impl.3"));
        }
    }

    private boolean isSinglePrimaryType(String assetType) {
        return ASSET_TYPE_CHARACTER.equals(assetType) || ASSET_TYPE_PROP.equals(assetType);
    }

    private void validateAssetType(String assetType, Long formId) {
        if (!ASSET_TYPE_CHARACTER.equals(assetType)
                && !ASSET_TYPE_SCENE.equals(assetType)
                && !ASSET_TYPE_PROP.equals(assetType)) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.form_image_selection_service_impl.14", formId, assetType));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.form_image_selection_service_impl.4"));
        }
    }

    private void clearSelectedImages(Long formId, Long excludedImageId, Long userId, Date now) {
        LambdaUpdateWrapper<RightHandRolePropSceneFormImage> update = Wrappers.lambdaUpdate();
        update.eq(RightHandRolePropSceneFormImage::getFormId, formId);
        update.eq(RightHandRolePropSceneFormImage::getUserId, userId);
        update.eq(RightHandRolePropSceneFormImage::getIsUse, 1);
        update.eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL);
        if (Objects.nonNull(excludedImageId)) {
            update.ne(RightHandRolePropSceneFormImage::getId, excludedImageId);
        }
        update.set(RightHandRolePropSceneFormImage::getIsUse, 0);
        update.set(RightHandRolePropSceneFormImage::getUpdateTime, now);
        update.set(RightHandRolePropSceneFormImage::getUpdateBy, String.valueOf(userId));
        formImageService.update(update);
    }

    private void setImageSelection(Long imageId, Long formId, Long userId, int isUse, Date now) {
        LambdaUpdateWrapper<RightHandRolePropSceneFormImage> update = Wrappers.lambdaUpdate();
        update.eq(RightHandRolePropSceneFormImage::getId, imageId);
        update.eq(RightHandRolePropSceneFormImage::getFormId, formId);
        update.eq(RightHandRolePropSceneFormImage::getUserId, userId);
        update.eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL);
        update.set(RightHandRolePropSceneFormImage::getIsUse, isUse);
        update.set(RightHandRolePropSceneFormImage::getUpdateTime, now);
        update.set(RightHandRolePropSceneFormImage::getUpdateBy, String.valueOf(userId));
        if (!formImageService.update(update)) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.form_image_selection_service_impl.15",
                    imageId,
                    formId,
                    userId,
                    isUse));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.form_image_selection_service_impl.5"));
        }
    }
}
