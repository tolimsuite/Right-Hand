package cn.tolim.righthand.application.core.project.service;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicAsset;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandUserComicAsset;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicAssetService;
import cn.tolim.righthand.application.core.platform.service.IRightHandUserComicAssetService;
import cn.tolim.righthand.application.core.platform.util.HiddenStylePromptJsonUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.Locale;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class ProjectStyleSnapshotService {
    public static final String SOURCE_OFFICIAL = "official";

    public static final String SOURCE_CUSTOM = "custom";

    private static final String ASSET_TYPE_STYLE = "style";

    private static final String NORMAL_FLAG = "0";

    @Autowired
    private IRightHandComicAssetService comicAssetService;

    @Autowired
    private IRightHandUserComicAssetService userComicAssetService;

    public ResolvedProjectStyle resolve(String styleSource, Long styleAssetId, Long userId) {
        if (StrUtil.isBlank(styleSource) || Objects.isNull(styleAssetId)) {
            log.info("解析项目风格失败，来源或ID为空: source={}, assetId={}, userId={}", styleSource, styleAssetId, userId);
            throw new ServiceException("请选择风格");
        }
        String normalizedSource = styleSource.trim().toLowerCase(Locale.ROOT);
        if (Objects.equals(SOURCE_OFFICIAL, normalizedSource)) {
            return resolveOfficial(styleAssetId);
        }
        if (Objects.equals(SOURCE_CUSTOM, normalizedSource)) {
            return resolveCustom(styleAssetId, userId);
        }
        log.info("解析项目风格失败，来源非法: source={}, assetId={}, userId={}", styleSource, styleAssetId, userId);
        throw new ServiceException("风格来源错误");
    }

    public String resolveCharacterPrompt(RightHandComicProject project) {
        if (Objects.isNull(project)) {
            return "";
        }
        return HiddenStylePromptJsonUtils.resolve(
                project.getHiddenStylePromptJson(),
                HiddenStylePromptJsonUtils.KEY_CHARACTER,
                project.getVideoStyleValue());
    }

    private ResolvedProjectStyle resolveOfficial(Long styleAssetId) {
        RightHandComicAsset asset = comicAssetService.getOne(
                Wrappers.<RightHandComicAsset>lambdaQuery()
                        .select(
                                RightHandComicAsset::getId, RightHandComicAsset::getAssetName,
                                RightHandComicAsset::getPromptText, RightHandComicAsset::getHiddenStylePromptJson)
                        .eq(RightHandComicAsset::getId, styleAssetId)
                        .eq(RightHandComicAsset::getAssetType, ASSET_TYPE_STYLE)
                        .eq(RightHandComicAsset::getDelFlag, NORMAL_FLAG)
                        .last("LIMIT 1"),
                false);
        if (Objects.isNull(asset) || StrUtil.isBlank(asset.getAssetName()) || StrUtil.isBlank(asset.getPromptText())) {
            log.info("官方风格无效: assetId={}", styleAssetId);
            throw new ServiceException("风格不可用");
        }
        return new ResolvedProjectStyle(
                asset.getAssetName(),
                asset.getPromptText(),
                normalizeStoredJson(asset.getHiddenStylePromptJson(), styleAssetId, SOURCE_OFFICIAL));
    }

    private ResolvedProjectStyle resolveCustom(Long styleAssetId, Long userId) {
        RightHandUserComicAsset asset = userComicAssetService.getOne(
                Wrappers.<RightHandUserComicAsset>lambdaQuery()
                        .select(
                                RightHandUserComicAsset::getId, RightHandUserComicAsset::getAssetName,
                                RightHandUserComicAsset::getPromptText,
                                        RightHandUserComicAsset::getHiddenStylePromptJson)
                        .eq(RightHandUserComicAsset::getId, styleAssetId)
                        .eq(RightHandUserComicAsset::getUserId, userId)
                        .eq(RightHandUserComicAsset::getAssetType, ASSET_TYPE_STYLE)
                        .eq(RightHandUserComicAsset::getStatus, NORMAL_FLAG)
                        .eq(RightHandUserComicAsset::getDelFlag, NORMAL_FLAG)
                        .last("LIMIT 1"),
                false);
        if (Objects.isNull(asset) || StrUtil.isBlank(asset.getAssetName()) || StrUtil.isBlank(asset.getPromptText())) {
            log.info("自定义风格无效或无权访问: assetId={}, userId={}", styleAssetId, userId);
            throw new ServiceException("风格不可用");
        }
        String hiddenJson = asset.getHiddenStylePromptJson();
        if (StrUtil.isBlank(hiddenJson)) {
            hiddenJson = HiddenStylePromptJsonUtils.fromCharacterPrompt(asset.getPromptText());
        }
        return new ResolvedProjectStyle(
                asset.getAssetName(),
                asset.getPromptText(),
                normalizeStoredJson(hiddenJson, styleAssetId, SOURCE_CUSTOM));
    }

    private String normalizeStoredJson(String json, Long styleAssetId, String source) {
        if (StrUtil.isBlank(json)) {
            return null;
        }
        try {
            return HiddenStylePromptJsonUtils.normalize(json);
        } catch (IllegalArgumentException e) {
            log.error("风格隐藏模板格式错误: source={}, assetId={}", source, styleAssetId, e);
            throw new ServiceException("风格配置错误");
        }
    }

    public record ResolvedProjectStyle(String styleName, String publicPrompt, String hiddenPromptJson) {}
}
