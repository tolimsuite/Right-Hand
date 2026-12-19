package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicAsset;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicAssetCategory;
import cn.tolim.righthand.application.core.platform.enums.StyleCategoryEnum;
import cn.tolim.righthand.application.core.platform.mapper.RightHandComicAssetMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicAssetCategoryService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicAssetService;
import cn.tolim.righthand.application.core.platform.util.HiddenStylePromptJsonUtils;
import cn.tolim.righthand.application.core.platform.vo.StyleCategoryVO;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class RightHandComicAssetServiceImpl extends ServiceImpl<RightHandComicAssetMapper, RightHandComicAsset>
        implements IRightHandComicAssetService {
    private static final String ASSET_TYPE_STYLE = "style";
    private static final int DEFAULT_SORT_ORDER = 1000;
    private static final int MAX_SORT_ORDER = 999999;

    @Autowired
    private IRightHandComicAssetCategoryService rightHandComicAssetCategoryService;

    @Override
    public RightHandComicAsset selectRightHandComicAssetById(Long id) {
        RightHandComicAsset asset = this.getById(id);
        if (Objects.nonNull(asset)) {
            attachStyleCategories(List.of(asset));
        }
        return asset;
    }

    @Override
    public List<RightHandComicAsset> selectRightHandComicAssetList(RightHandComicAsset rightHandComicAsset) {
        LambdaQueryWrapper<RightHandComicAsset> lambdaQueryWrapper = Wrappers.lambdaQuery();
        lambdaQueryWrapper.select(
                RightHandComicAsset::getId,
                RightHandComicAsset::getAssetType,
                RightHandComicAsset::getAssetName,
                RightHandComicAsset::getPersonalityDesc,
                RightHandComicAsset::getPromptText,
                RightHandComicAsset::getImageUrl,
                RightHandComicAsset::getIsRecommended,
                RightHandComicAsset::getSortOrder,
                RightHandComicAsset::getDelFlag,
                RightHandComicAsset::getCreateTime,
                RightHandComicAsset::getCreateBy,
                RightHandComicAsset::getUpdateTime,
                RightHandComicAsset::getUpdateBy,
                RightHandComicAsset::getRemark);
        if (StrUtil.isNotBlank(rightHandComicAsset.getAssetType())) {
            lambdaQueryWrapper.eq(RightHandComicAsset::getAssetType, rightHandComicAsset.getAssetType());
        }
        if (StrUtil.isNotBlank(rightHandComicAsset.getAssetName())) {
            lambdaQueryWrapper.like(RightHandComicAsset::getAssetName, rightHandComicAsset.getAssetName());
        }
        if (Objects.nonNull(rightHandComicAsset.getIsRecommended())) {
            lambdaQueryWrapper.eq(RightHandComicAsset::getIsRecommended, rightHandComicAsset.getIsRecommended());
        }
        String categoryCode = normalizeStyleCategoryFilter(rightHandComicAsset.getCategoryCode());
        applyStyleCategoryFilter(lambdaQueryWrapper, categoryCode);
        if (Objects.equals(ASSET_TYPE_STYLE, rightHandComicAsset.getAssetType()) || StrUtil.isNotBlank(categoryCode)) {
            lambdaQueryWrapper
                    .orderByDesc(RightHandComicAsset::getIsRecommended)
                    .orderByAsc(RightHandComicAsset::getSortOrder)
                    .orderByAsc(RightHandComicAsset::getId);
        } else {
            lambdaQueryWrapper.orderByDesc(RightHandComicAsset::getCreateTime).orderByDesc(RightHandComicAsset::getId);
        }
        List<RightHandComicAsset> list = this.list(lambdaQueryWrapper);
        attachStyleCategories(list);
        return list;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int insertRightHandComicAsset(RightHandComicAsset rightHandComicAsset) {
        normalizeAndValidateStyleSettings(rightHandComicAsset, false);
        rightHandComicAsset.setHiddenStylePromptJson(normalizeHiddenStylePrompt(
                rightHandComicAsset.getHiddenStylePromptJson(), rightHandComicAsset.getId()));
        rightHandComicAsset.setCreateTime(DateUtils.getNowDate());
        boolean saved = this.save(rightHandComicAsset);
        if (saved) {
            replaceCategoryRelations(rightHandComicAsset.getId(), rightHandComicAsset.getCategoryCodes());
        }
        return saved ? 1 : 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int updateRightHandComicAsset(RightHandComicAsset rightHandComicAsset) {
        normalizeAndValidateStyleSettings(rightHandComicAsset, true);
        rightHandComicAsset.setHiddenStylePromptJson(normalizeHiddenStylePrompt(
                rightHandComicAsset.getHiddenStylePromptJson(), rightHandComicAsset.getId()));
        rightHandComicAsset.setUpdateTime(DateUtils.getNowDate());
        boolean updated = this.updateById(rightHandComicAsset);
        if (updated) {
            replaceCategoryRelations(rightHandComicAsset.getId(), rightHandComicAsset.getCategoryCodes());
        }
        return updated ? 1 : 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int deleteRightHandComicAssetByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        List<Long> idList = Arrays.asList(ids);
        boolean removed = this.removeByIds(idList);
        if (!removed) {
            return 0;
        }
        rightHandComicAssetCategoryService.remove(Wrappers.<RightHandComicAssetCategory>lambdaQuery()
                .in(RightHandComicAssetCategory::getAssetId, idList));
        return 1;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int deleteRightHandComicAssetById(Long id) {
        if (id == null) {
            return 0;
        }
        boolean removed = this.removeById(id);
        if (!removed) {
            return 0;
        }
        rightHandComicAssetCategoryService.remove(
                Wrappers.<RightHandComicAssetCategory>lambdaQuery().eq(RightHandComicAssetCategory::getAssetId, id));
        return 1;
    }

    @Override
    public String normalizeStyleCategoryFilter(String categoryCode) {
        if (StrUtil.isBlank(categoryCode) || Objects.equals(StyleCategoryEnum.ALL_CODE, categoryCode.trim())) {
            return null;
        }
        String normalized = categoryCode.trim();
        if (Objects.isNull(StyleCategoryEnum.fromCode(normalized))) {
            log.error("风格分类筛选非法: categoryCode={}", categoryCode);
            throw new ServiceException("分类错误");
        }
        return normalized;
    }

    @Override
    public void applyStyleCategoryFilter(LambdaQueryWrapper<RightHandComicAsset> wrapper, String categoryCode) {
        if (StrUtil.isBlank(categoryCode)) {
            return;
        }
        wrapper.eq(RightHandComicAsset::getAssetType, ASSET_TYPE_STYLE);
        wrapper.apply(
                "EXISTS (SELECT 1 FROM right_hand_comic_asset_category ac "
                        + "WHERE ac.asset_id = right_hand_comic_asset.id AND ac.category_code = {0})",
                categoryCode);
    }

    @Override
    public void attachStyleCategories(List<RightHandComicAsset> assets) {
        if (CollectionUtil.isEmpty(assets)) {
            return;
        }
        List<Long> styleIds = assets.stream()
                .filter(a -> Objects.equals(ASSET_TYPE_STYLE, a.getAssetType()))
                .map(RightHandComicAsset::getId)
                .filter(Objects::nonNull)
                .toList();
        Map<Long, List<StyleCategoryVO>> grouped = new HashMap<>();
        if (CollectionUtil.isNotEmpty(styleIds)) {
            List<RightHandComicAssetCategory> relations =
                    rightHandComicAssetCategoryService.list(Wrappers.<RightHandComicAssetCategory>lambdaQuery()
                            .select(
                                    RightHandComicAssetCategory::getAssetId,
                                    RightHandComicAssetCategory::getCategoryCode)
                            .in(RightHandComicAssetCategory::getAssetId, styleIds));
            grouped = relations.stream()
                    .filter(r -> Objects.nonNull(StyleCategoryEnum.fromCode(r.getCategoryCode())))
                    .sorted(Comparator.comparingInt(
                            r -> StyleCategoryEnum.fromCode(r.getCategoryCode()).getSortOrder()))
                    .collect(Collectors.groupingBy(
                            RightHandComicAssetCategory::getAssetId,
                            HashMap::new,
                            Collectors.mapping(
                                    r -> toCategoryVO(StyleCategoryEnum.fromCode(r.getCategoryCode())),
                                    Collectors.toList())));
        }
        for (RightHandComicAsset asset : assets) {
            List<StyleCategoryVO> categories = new ArrayList<>(grouped.getOrDefault(asset.getId(), List.of()));
            asset.setCategories(categories);
            asset.setCategoryCodes(
                    categories.stream().map(StyleCategoryVO::getCode).toList());
        }
    }

    @Override
    public List<StyleCategoryVO> listStyleCategoryOptions(boolean includeAll) {
        List<StyleCategoryVO> result = new ArrayList<>();
        if (includeAll) {
            result.add(new StyleCategoryVO(StyleCategoryEnum.ALL_CODE, "全部"));
        }
        result.addAll(StyleCategoryEnum.sortedValues().stream()
                .map(this::toCategoryVO)
                .toList());
        return result;
    }

    private void normalizeAndValidateStyleSettings(RightHandComicAsset asset, boolean editing) {
        if (Objects.isNull(asset)) {
            log.error("官方素材保存失败: 请求为空");
            throw new ServiceException("参数错误");
        }
        RightHandComicAsset current = null;
        if (editing) {
            if (Objects.isNull(asset.getId())) {
                log.error("官方素材修改失败: ID为空");
                throw new ServiceException("参数错误");
            }
            current = this.getById(asset.getId());
            if (Objects.isNull(current)) {
                log.error("官方素材修改失败: id={}", asset.getId());
                throw new ServiceException("素材不存在");
            }
        }
        String assetType = StrUtil.isBlank(asset.getAssetType()) && Objects.nonNull(current)
                ? current.getAssetType()
                : StrUtil.trim(asset.getAssetType());
        asset.setAssetType(assetType);
        int sortOrder = Objects.isNull(asset.getSortOrder())
                ? (Objects.nonNull(current) && Objects.nonNull(current.getSortOrder())
                        ? current.getSortOrder()
                        : DEFAULT_SORT_ORDER)
                : asset.getSortOrder();
        if (sortOrder < 0 || sortOrder > MAX_SORT_ORDER) {
            log.error("官方素材排序号非法: id={}, sortOrder={}", asset.getId(), sortOrder);
            throw new ServiceException("排序号错误");
        }
        asset.setSortOrder(sortOrder);

        if (!Objects.equals(ASSET_TYPE_STYLE, assetType)) {
            asset.setIsRecommended(false);
            asset.setCategories(List.of());
            asset.setCategoryCodes(List.of());
            return;
        }
        if (Objects.isNull(asset.getIsRecommended()) && Objects.nonNull(current)) {
            asset.setIsRecommended(Boolean.TRUE.equals(current.getIsRecommended()));
        } else {
            asset.setIsRecommended(Boolean.TRUE.equals(asset.getIsRecommended()));
        }
        List<String> categoryCodes = asset.getCategoryCodes();
        if (categoryCodes == null && Objects.nonNull(current)) {
            attachStyleCategories(List.of(current));
            categoryCodes = current.getCategoryCodes();
        }
        if (CollectionUtil.isEmpty(categoryCodes)) {
            log.error("官方风格分类为空: id={}", asset.getId());
            throw new ServiceException("请选择分类");
        }
        Set<String> distinctCodes = new LinkedHashSet<>();
        for (String categoryCode : categoryCodes) {
            String code = StrUtil.trim(categoryCode);
            if (StrUtil.isBlank(code)
                    || Objects.equals(StyleCategoryEnum.ALL_CODE, code)
                    || Objects.isNull(StyleCategoryEnum.fromCode(code))) {
                log.error("官方风格分类非法: id={}, code={}", asset.getId(), code);
                throw new ServiceException("分类错误");
            }
            distinctCodes.add(code);
        }
        asset.setCategoryCodes(distinctCodes.stream()
                .map(StyleCategoryEnum::fromCode)
                .sorted(Comparator.comparingInt(StyleCategoryEnum::getSortOrder))
                .map(StyleCategoryEnum::getCode)
                .toList());
    }

    private void replaceCategoryRelations(Long assetId, List<String> categoryCodes) {
        rightHandComicAssetCategoryService.remove(Wrappers.<RightHandComicAssetCategory>lambdaQuery()
                .eq(RightHandComicAssetCategory::getAssetId, assetId));
        if (CollectionUtil.isEmpty(categoryCodes)) {
            return;
        }
        List<RightHandComicAssetCategory> relations = categoryCodes.stream()
                .map(code -> {
                    RightHandComicAssetCategory relation = new RightHandComicAssetCategory();
                    relation.setAssetId(assetId);
                    relation.setCategoryCode(code);
                    return relation;
                })
                .toList();
        if (!rightHandComicAssetCategoryService.saveBatch(relations)) {
            log.error("官方风格分类关系保存失败: assetId={}", assetId);
            throw new ServiceException("分类保存失败");
        }
    }

    private StyleCategoryVO toCategoryVO(StyleCategoryEnum category) {
        return new StyleCategoryVO(category.getCode(), category.getLabel());
    }

    private String normalizeHiddenStylePrompt(String json, Long id) {
        try {
            return HiddenStylePromptJsonUtils.normalize(json);
        } catch (IllegalArgumentException e) {
            log.error("官方风格隐藏模板格式错误: id={}", id, e);
            throw new ServiceException("隐藏风格格式错误");
        }
    }
}
