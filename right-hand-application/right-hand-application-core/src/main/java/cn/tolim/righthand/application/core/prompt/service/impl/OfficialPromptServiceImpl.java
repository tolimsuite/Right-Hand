package cn.tolim.righthand.application.core.prompt.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandPromptLib;
import cn.tolim.righthand.application.core.platform.service.IRightHandPromptLibService;
import cn.tolim.righthand.application.core.prompt.constant.OfficialPromptCategory;
import cn.tolim.righthand.application.core.prompt.dto.OfficialPromptItemDetailRequest;
import cn.tolim.righthand.application.core.prompt.dto.OfficialPromptItemListRequest;
import cn.tolim.righthand.application.core.prompt.service.IOfficialPromptService;
import cn.tolim.righthand.application.core.prompt.vo.OfficialPromptCategoryVO;
import cn.tolim.righthand.application.core.prompt.vo.OfficialPromptItemVO;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class OfficialPromptServiceImpl implements IOfficialPromptService {

    private static final Long OFFICIAL_USER_ID = 0L;
    private static final String STATUS_NORMAL = "0";
    private static final String DEL_FLAG_NORMAL = "0";

    @Resource
    private IRightHandPromptLibService rightHandPromptLibService;

    @Override
    public List<OfficialPromptCategoryVO> listCategories() {
        LambdaQueryWrapper<RightHandPromptLib> wrapper = Wrappers.lambdaQuery();
        wrapper.select(RightHandPromptLib::getPromptType);
        wrapper.eq(RightHandPromptLib::getUserId, OFFICIAL_USER_ID);
        wrapper.eq(RightHandPromptLib::getStatus, STATUS_NORMAL);
        wrapper.eq(RightHandPromptLib::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.in(RightHandPromptLib::getPromptType, OfficialPromptCategory.codes());

        List<RightHandPromptLib> list = rightHandPromptLibService.list(wrapper);
        Map<String, Long> countMap = list.stream()
                .filter(p -> StrUtil.isNotBlank(p.getPromptType()))
                .collect(Collectors.groupingBy(RightHandPromptLib::getPromptType, Collectors.counting()));

        List<OfficialPromptCategoryVO> result = new ArrayList<>();
        for (OfficialPromptCategory.Definition def : OfficialPromptCategory.all()) {
            Long count = countMap.getOrDefault(def.getCode(), 0L);
            result.add(OfficialPromptCategoryVO.builder()
                    .categoryCode(def.getCode())
                    .categoryName(def.getName())
                    .itemCount(count.intValue())
                    .sortOrder(def.getSortOrder())
                    .build());
        }
        return result;
    }

    @Override
    public IPage<OfficialPromptItemVO> listItems(OfficialPromptItemListRequest request) {
        if (Objects.isNull(request)) {
            log.error(Messages.get("log.application_core.prompt.service.impl.official_prompt_service_impl.1"));
            throw new RuntimeException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }

        int pageNum = Objects.isNull(request.getPageNum()) || request.getPageNum() < 1 ? 1 : request.getPageNum();
        int pageSize = Objects.isNull(request.getPageSize()) || request.getPageSize() < 1 ? 20 : request.getPageSize();

        Set<String> codes = resolveCategoryCodes(request.getCategoryCode(), request.getCategoryCodes());

        LambdaQueryWrapper<RightHandPromptLib> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandPromptLib::getId,
                RightHandPromptLib::getPromptType,
                RightHandPromptLib::getPromptName,
                RightHandPromptLib::getPromptContent,
                RightHandPromptLib::getPromptContentEn,
                RightHandPromptLib::getCoverUrl,
                RightHandPromptLib::getSortOrder,
                RightHandPromptLib::getRemark);
        wrapper.eq(RightHandPromptLib::getUserId, OFFICIAL_USER_ID);
        wrapper.eq(RightHandPromptLib::getStatus, STATUS_NORMAL);
        wrapper.eq(RightHandPromptLib::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.in(RightHandPromptLib::getPromptType, codes);
        if (StrUtil.isNotBlank(request.getKeyword())) {
            wrapper.like(RightHandPromptLib::getPromptName, request.getKeyword());
        }
        wrapper.orderByAsc(RightHandPromptLib::getSortOrder);
        wrapper.orderByAsc(RightHandPromptLib::getId);

        Page<RightHandPromptLib> page = new Page<>(pageNum, pageSize);
        IPage<RightHandPromptLib> result = rightHandPromptLibService.page(page, wrapper);

        List<OfficialPromptItemVO> voList =
                result.getRecords().stream().map(this::toItemVO).collect(Collectors.toList());

        Page<OfficialPromptItemVO> voPage = new Page<>(result.getCurrent(), result.getSize(), result.getTotal());
        voPage.setRecords(voList);
        return voPage;
    }

    @Override
    public OfficialPromptItemVO getItemDetail(OfficialPromptItemDetailRequest request) {
        if (Objects.isNull(request) || Objects.isNull(request.getId())) {
            log.error(Messages.get("log.application_core.prompt.service.impl.official_prompt_service_impl.2"));
            throw new RuntimeException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }

        LambdaQueryWrapper<RightHandPromptLib> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandPromptLib::getId,
                RightHandPromptLib::getPromptType,
                RightHandPromptLib::getPromptName,
                RightHandPromptLib::getPromptContent,
                RightHandPromptLib::getPromptContentEn,
                RightHandPromptLib::getCoverUrl,
                RightHandPromptLib::getSortOrder,
                RightHandPromptLib::getRemark);
        wrapper.eq(RightHandPromptLib::getId, request.getId());
        wrapper.eq(RightHandPromptLib::getUserId, OFFICIAL_USER_ID);
        wrapper.eq(RightHandPromptLib::getStatus, STATUS_NORMAL);
        wrapper.eq(RightHandPromptLib::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.last("LIMIT 1");

        RightHandPromptLib entity =
                rightHandPromptLibService.list(wrapper).stream().findFirst().orElse(null);
        if (Objects.isNull(entity)) {
            log.error(Messages.get(
                    "log.application_core.prompt.service.impl.official_prompt_service_impl.3", request.getId()));
            throw new RuntimeException(
                    Messages.get("error.application_core.prompt.service.impl.official_prompt_service_impl.1"));
        }
        if (!OfficialPromptCategory.isAllowed(entity.getPromptType())) {
            log.error(Messages.get(
                    "log.application_core.prompt.service.impl.official_prompt_service_impl.4",
                    entity.getId(),
                    entity.getPromptType()));
            throw new RuntimeException(
                    Messages.get("error.application_core.prompt.service.impl.official_prompt_service_impl.1"));
        }
        return toItemVO(entity);
    }

    private Set<String> resolveCategoryCodes(String single, List<String> multi) {
        Set<String> merged = new LinkedHashSet<>();
        if (StrUtil.isNotBlank(single)) {
            merged.add(single);
        }
        if (CollectionUtil.isNotEmpty(multi)) {
            for (String code : multi) {
                if (StrUtil.isNotBlank(code)) {
                    merged.add(code);
                }
            }
        }
        if (merged.isEmpty()) {
            log.error(Messages.get(
                    "log.application_core.prompt.service.impl.official_prompt_service_impl.5", single, multi));
            throw new RuntimeException(
                    Messages.get("error.application_core.prompt.service.impl.official_prompt_service_impl.2"));
        }
        Set<String> illegal = new HashSet<>();
        for (String code : merged) {
            if (!OfficialPromptCategory.isAllowed(code)) {
                illegal.add(code);
            }
        }
        if (!illegal.isEmpty()) {
            log.error(Messages.get("log.application_core.prompt.service.impl.official_prompt_service_impl.6", illegal));
            throw new RuntimeException(
                    Messages.get("error.application_core.prompt.service.impl.official_prompt_service_impl.3"));
        }
        return merged;
    }

    private OfficialPromptItemVO toItemVO(RightHandPromptLib entity) {
        return OfficialPromptItemVO.builder()
                .id(entity.getId())
                .categoryCode(entity.getPromptType())
                .categoryName(OfficialPromptCategory.nameOf(entity.getPromptType()))
                .itemName(entity.getPromptName())
                .promptText(entity.getPromptContent())
                .promptTextEn(entity.getPromptContentEn())
                .coverUrl(entity.getCoverUrl())
                .sortOrder(entity.getSortOrder())
                .remark(entity.getRemark())
                .build();
    }
}
