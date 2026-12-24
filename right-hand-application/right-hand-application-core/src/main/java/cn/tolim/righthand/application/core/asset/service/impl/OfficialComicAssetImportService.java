package cn.tolim.righthand.application.core.asset.service.impl;

import cn.tolim.righthand.application.core.asset.vo.OfficialComicAssetImportResultVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicAsset;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicAssetCategory;
import cn.tolim.righthand.application.core.platform.mapper.RightHandComicAssetCategoryMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandComicAssetMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class OfficialComicAssetImportService {
    private static final String STYLE_ASSET_TYPE = "style";
    private static final String IMPORT_MARKER_PREFIX = OfficialComicAssetSourceParser.IMPORT_MARKER_PREFIX;
    private static final String LEGACY_IMPORT_MARKER_PREFIX =
            OfficialComicAssetSourceParser.LEGACY_IMPORT_MARKER_PREFIX;

    private final RightHandComicAssetMapper comicAssetMapper;
    private final RightHandComicAssetCategoryMapper categoryMapper;
    private final OfficialComicAssetSourceParser sourceParser = new OfficialComicAssetSourceParser();

    public OfficialComicAssetImportService(
            RightHandComicAssetMapper comicAssetMapper, RightHandComicAssetCategoryMapper categoryMapper) {
        this.comicAssetMapper = comicAssetMapper;
        this.categoryMapper = categoryMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public OfficialComicAssetImportResultVO importOfficialAssets() {
        List<OfficialComicAssetPreset> presets = sourceParser.parseResource();
        List<RightHandComicAsset> existingRows = selectExistingAssets();
        Map<Long, RightHandComicAsset> bySourceId = new HashMap<>();
        Map<String, RightHandComicAsset> byNaturalKey = new HashMap<>();
        for (RightHandComicAsset row : existingRows) {
            String createBy = row.getCreateBy();
            String markerPrefix = createBy == null || !createBy.startsWith(LEGACY_IMPORT_MARKER_PREFIX)
                    ? IMPORT_MARKER_PREFIX
                    : LEGACY_IMPORT_MARKER_PREFIX;
            if (createBy != null && createBy.startsWith(markerPrefix)) {
                try {
                    long sourceId = Long.parseLong(createBy.substring(markerPrefix.length()));
                    if (bySourceId.putIfAbsent(sourceId, row) != null) {
                        throw markerConflict(createBy);
                    }
                } catch (NumberFormatException ignored) {
                    // A non-numeric suffix cannot be a source marker; the natural key still applies.
                }
            }
            byNaturalKey.putIfAbsent(naturalKey(row.getAssetType(), row.getAssetName()), row);
        }
        Map<Long, Set<String>> categoriesByAsset = loadCategoryCodes();

        int inserted = 0;
        int updated = 0;
        int unchanged = 0;
        int categoryRelationsInserted = 0;
        for (OfficialComicAssetPreset preset : presets) {
            RightHandComicAsset byMarker = bySourceId.get(preset.sourceId());
            RightHandComicAsset byName = byNaturalKey.get(naturalKey(preset.assetType(), preset.assetName()));
            if (byMarker != null && byName != null && !Objects.equals(byMarker.getId(), byName.getId())) {
                throw markerConflict(IMPORT_MARKER_PREFIX + preset.sourceId());
            }
            RightHandComicAsset existing = byMarker != null ? byMarker : byName;
            if (existing == null) {
                RightHandComicAsset created = new RightHandComicAsset();
                applySourceFields(created, preset);
                created.setIsRecommended(false);
                created.setSortOrder((int) preset.sourceId());
                if (comicAssetMapper.insert(created) != 1 || created.getId() == null) {
                    throw writeFailed(preset.assetName());
                }
                categoryRelationsInserted += insertCategories(created.getId(), preset.categoryCodes());
                inserted++;
                continue;
            }
            boolean changed = !sameSourceFields(existing, preset);
            if (changed) {
                applySourceFields(existing, preset);
                if (comicAssetMapper.updateOfficialAsset(existing) != 1) {
                    throw writeFailed(preset.assetName());
                }
            }
            boolean categoriesMissing = STYLE_ASSET_TYPE.equals(preset.assetType())
                    && categoriesByAsset
                            .getOrDefault(existing.getId(), Set.of())
                            .isEmpty()
                    && !preset.categoryCodes().isEmpty();
            if (categoriesMissing) {
                categoryRelationsInserted += insertCategories(existing.getId(), preset.categoryCodes());
            }
            if (changed || categoriesMissing) {
                updated++;
            } else {
                unchanged++;
            }
        }
        int styleCount = (int) presets.stream()
                .filter(preset -> STYLE_ASSET_TYPE.equals(preset.assetType()))
                .count();
        int categoryRelations = presets.stream()
                .mapToInt(preset -> preset.categoryCodes().size())
                .sum();
        log.info(Messages.get(
                "log.application_core.asset.service.impl.official_comic_asset_import_service.1",
                presets.size(),
                inserted,
                updated,
                unchanged,
                styleCount,
                categoryRelations,
                categoryRelationsInserted));
        return new OfficialComicAssetImportResultVO(
                presets.size(), inserted, updated, unchanged, styleCount, categoryRelations, categoryRelationsInserted);
    }

    private List<RightHandComicAsset> selectExistingAssets() {
        LambdaQueryWrapper<RightHandComicAsset> query = Wrappers.lambdaQuery();
        return comicAssetMapper.selectList(query);
    }

    private Map<Long, Set<String>> loadCategoryCodes() {
        LambdaQueryWrapper<RightHandComicAssetCategory> query = Wrappers.lambdaQuery();
        List<RightHandComicAssetCategory> relations = categoryMapper.selectList(query);
        Map<Long, Set<String>> grouped = new HashMap<>();
        for (RightHandComicAssetCategory relation : relations) {
            grouped.computeIfAbsent(relation.getAssetId(), ignored -> new LinkedHashSet<>())
                    .add(relation.getCategoryCode());
        }
        return grouped;
    }

    private void applySourceFields(RightHandComicAsset asset, OfficialComicAssetPreset preset) {
        asset.setAssetType(preset.assetType());
        asset.setAssetName(preset.assetName());
        asset.setPersonalityDesc(preset.personalityDesc());
        asset.setPromptText(preset.promptText());
        asset.setImageUrl(preset.imageUrl());
        asset.setDelFlag(preset.delFlag());
        asset.setCreateBy(IMPORT_MARKER_PREFIX + preset.sourceId());
        asset.setCreateTime(preset.createTime());
        asset.setUpdateBy(preset.updateBy());
        asset.setUpdateTime(preset.updateTime());
        asset.setRemark(preset.remark());
    }

    private static boolean sameSourceFields(RightHandComicAsset asset, OfficialComicAssetPreset preset) {
        return Objects.equals(asset.getAssetType(), preset.assetType())
                && Objects.equals(asset.getAssetName(), preset.assetName())
                && Objects.equals(asset.getPersonalityDesc(), preset.personalityDesc())
                && Objects.equals(asset.getPromptText(), preset.promptText())
                && Objects.equals(asset.getImageUrl(), preset.imageUrl())
                && Objects.equals(asset.getDelFlag(), preset.delFlag())
                && Objects.equals(asset.getCreateBy(), IMPORT_MARKER_PREFIX + preset.sourceId())
                && sameInstant(asset.getCreateTime(), preset.createTime())
                && Objects.equals(asset.getUpdateBy(), preset.updateBy())
                && sameInstant(asset.getUpdateTime(), preset.updateTime())
                && Objects.equals(asset.getRemark(), preset.remark());
    }

    private static boolean sameInstant(Date left, Date right) {
        if (left == null || right == null) {
            return left == right;
        }
        return left.getTime() == right.getTime();
    }

    private int insertCategories(Long assetId, List<String> categoryCodes) {
        int inserted = 0;
        for (String categoryCode : categoryCodes) {
            RightHandComicAssetCategory relation = new RightHandComicAssetCategory();
            relation.setAssetId(assetId);
            relation.setCategoryCode(categoryCode);
            if (categoryMapper.insert(relation) != 1) {
                throw new ServiceException(Messages.get(
                        "error.application_core.asset.service.impl.official_comic_asset_import_service.8", assetId));
            }
            inserted++;
        }
        return inserted;
    }

    private static String naturalKey(String assetType, String assetName) {
        return assetType + "/" + assetName;
    }

    private static ServiceException markerConflict(String marker) {
        return new ServiceException(Messages.get(
                "error.application_core.asset.service.impl.official_comic_asset_import_service.6", marker));
    }

    private static ServiceException writeFailed(String assetName) {
        return new ServiceException(Messages.get(
                "error.application_core.asset.service.impl.official_comic_asset_import_service.7", assetName));
    }
}
