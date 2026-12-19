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
        log.info("形态图片设为使用中: imageId={}, formId={}, assetType={}", imageId, form.getId(), asset.getAssetType());
    }

    @Override
    @Transactional
    public void unselectImage(Long imageId, Long userId) {
        RightHandRolePropSceneFormImage probe = requireImage(imageId, userId);
        RightHandRolePropSceneForm form = lockForm(probe.getFormId(), userId);
        RightHandRolePropSceneFormImage image = requireImageInForm(imageId, form.getId(), userId);
        if (!Objects.equals(image.getIsUse(), 1)) {
            log.info("形态图片已非使用中: imageId={}, formId={}", imageId, form.getId());
            return;
        }

        long selectedCount = formImageService.count(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                .select(RightHandRolePropSceneFormImage::getId)
                .eq(RightHandRolePropSceneFormImage::getFormId, form.getId())
                .eq(RightHandRolePropSceneFormImage::getUserId, userId)
                .eq(RightHandRolePropSceneFormImage::getIsUse, 1)
                .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL));
        if (selectedCount <= 1L) {
            log.info("取消形态主图失败，必须保留一张: imageId={}, formId={}", imageId, form.getId());
            throw new ServiceException("必须保留一张主图");
        }

        setImageSelection(imageId, form.getId(), userId, 0, DateUtils.getNowDate());
        log.info("形态图片取消使用: imageId={}, formId={}", imageId, form.getId());
    }

    @Override
    @Transactional
    public void saveGeneratedImage(RightHandRolePropSceneFormImage image, Long userId, boolean sceneSelectedByDefault) {
        if (Objects.isNull(image) || Objects.isNull(image.getFormId()) || Objects.isNull(userId)) {
            log.info("生成图片落库失败，参数缺失: formId={}, userId={}", Objects.nonNull(image) ? image.getFormId() : null, userId);
            throw new ServiceException("参数缺失");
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
            log.error("生成图片落库失败: formId={}, userId={}, assetType={}", form.getId(), userId, asset.getAssetType());
            throw new ServiceException("图片保存失败");
        }
        log.info(
                "生成图片已落库并应用使用规则: imageId={}, formId={}, assetType={}, isUse={}",
                image.getId(),
                form.getId(),
                asset.getAssetType(),
                image.getIsUse());
    }

    private RightHandRolePropSceneFormImage requireImage(Long imageId, Long userId) {
        if (Objects.isNull(imageId) || Objects.isNull(userId)) {
            log.info("形态图片状态处理失败，参数缺失: imageId={}, userId={}", imageId, userId);
            throw new ServiceException("参数缺失");
        }
        RightHandRolePropSceneFormImage image = formImageService.getOne(
                Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                        .select(
                                RightHandRolePropSceneFormImage::getId,
                                RightHandRolePropSceneFormImage::getFormId,
                                RightHandRolePropSceneFormImage::getIsUse)
                        .eq(RightHandRolePropSceneFormImage::getId, imageId)
                        .eq(RightHandRolePropSceneFormImage::getUserId, userId)
                        .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"),
                false);
        if (Objects.isNull(image)) {
            log.info("形态图片不存在: imageId={}, userId={}", imageId, userId);
            throw new ServiceException("图片不存在");
        }
        return image;
    }

    private RightHandRolePropSceneForm lockForm(Long formId, Long userId) {
        RightHandRolePropSceneForm form = formService.getOne(
                Wrappers.<RightHandRolePropSceneForm>lambdaQuery()
                        .select(
                                RightHandRolePropSceneForm::getId,
                                RightHandRolePropSceneForm::getAssetId,
                                RightHandRolePropSceneForm::getProjectId,
                                RightHandRolePropSceneForm::getEpisodeId,
                                RightHandRolePropSceneForm::getUserId)
                        .eq(RightHandRolePropSceneForm::getId, formId)
                        .eq(RightHandRolePropSceneForm::getUserId, userId)
                        .eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1 FOR UPDATE"),
                false);
        if (Objects.isNull(form)) {
            log.info("形态不存在或无权操作: formId={}, userId={}", formId, userId);
            throw new ServiceException("形态不存在");
        }
        return form;
    }

    private RightHandRolePropSceneFormImage requireImageInForm(Long imageId, Long formId, Long userId) {
        RightHandRolePropSceneFormImage image = formImageService.getOne(
                Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                        .select(RightHandRolePropSceneFormImage::getId, RightHandRolePropSceneFormImage::getIsUse)
                        .eq(RightHandRolePropSceneFormImage::getId, imageId)
                        .eq(RightHandRolePropSceneFormImage::getFormId, formId)
                        .eq(RightHandRolePropSceneFormImage::getUserId, userId)
                        .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"),
                false);
        if (Objects.isNull(image)) {
            log.info("形态图片状态已变化: imageId={}, formId={}, userId={}", imageId, formId, userId);
            throw new ServiceException("图片不存在");
        }
        return image;
    }

    private RightHandRolePropScene requireAsset(RightHandRolePropSceneForm form, Long userId) {
        RightHandRolePropScene asset = assetService.getOne(
                Wrappers.<RightHandRolePropScene>lambdaQuery()
                        .select(RightHandRolePropScene::getId, RightHandRolePropScene::getAssetType)
                        .eq(RightHandRolePropScene::getId, form.getAssetId())
                        .eq(RightHandRolePropScene::getUserId, userId)
                        .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"),
                false);
        if (Objects.isNull(asset)) {
            log.info("形态资产不存在或无权操作: formId={}, assetId={}, userId={}", form.getId(), form.getAssetId(), userId);
            throw new ServiceException("资产不存在");
        }
        return asset;
    }

    private void validateGeneratedImageRelation(
            RightHandRolePropSceneFormImage image, RightHandRolePropSceneForm form, Long userId) {
        if (!Objects.equals(image.getAssetId(), form.getAssetId())
                || !Objects.equals(image.getProjectId(), form.getProjectId())
                || !Objects.equals(image.getEpisodeId(), form.getEpisodeId())
                || !Objects.equals(image.getUserId(), userId)) {
            log.error(
                    "生成图片归属不一致: formId={}, imageAssetId={}, formAssetId={}, userId={}",
                    form.getId(),
                    image.getAssetId(),
                    form.getAssetId(),
                    userId);
            throw new ServiceException("图片归属异常");
        }
    }

    private boolean isSinglePrimaryType(String assetType) {
        return ASSET_TYPE_CHARACTER.equals(assetType) || ASSET_TYPE_PROP.equals(assetType);
    }

    private void validateAssetType(String assetType, Long formId) {
        if (!ASSET_TYPE_CHARACTER.equals(assetType)
                && !ASSET_TYPE_SCENE.equals(assetType)
                && !ASSET_TYPE_PROP.equals(assetType)) {
            log.error("形态资产类型异常: formId={}, assetType={}", formId, assetType);
            throw new ServiceException("资产类型异常");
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
            log.error("形态图片状态更新失败: imageId={}, formId={}, userId={}, isUse={}", imageId, formId, userId, isUse);
            throw new ServiceException("图片状态更新失败");
        }
    }
}
