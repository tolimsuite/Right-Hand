package cn.tolim.righthand.application.core.billing.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.billing.dto.CreditConsumeQueryRequest;
import cn.tolim.righthand.application.core.billing.service.ICreditConsumeQueryService;
import cn.tolim.righthand.application.core.billing.vo.CreditConsumeRecordVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.dto.BalanceConsumeAggDTO;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandBalanceLogService;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class CreditConsumeQueryServiceImpl implements ICreditConsumeQueryService {
    private final IRightHandBalanceLogService rightHandBalanceLogService;
    private final IRightHandAiModelService rightHandAiModelService;

    private static final Map<String, String> BIZ_TYPE_NAME = Map.of(
            "create", "媒体创作",
            "extract", "资产提取",
            "chat", "AI对话",
            "admin_adjust", "管理员调整");

    @Override
    public AjaxResult queryConsumeDetail(CreditConsumeQueryRequest request, Long userId) {
        int pageNum = Objects.isNull(request) ? 1 : request.resolvePageNum();
        int pageSize = Objects.isNull(request) ? 10 : request.resolvePageSize();

        PageHelper.startPage(pageNum, pageSize);
        List<BalanceConsumeAggDTO> aggList = rightHandBalanceLogService.selectUserConsumeAgg(userId);
        long total = new PageInfo<>(aggList).getTotal();
        Map<String, String> modelNameMap = loadModelNames(aggList);

        List<CreditConsumeRecordVO> voList = new ArrayList<>();
        for (BalanceConsumeAggDTO agg : aggList) {
            voList.add(toVO(agg, modelNameMap));
        }

        log.info(Messages.get(
                "log.application_core.billing.service.impl.credit_consume_query_service_impl.1",
                userId,
                pageNum,
                pageSize,
                total));
        return AjaxResult.success().put("total", total).put("data", voList);
    }

    private CreditConsumeRecordVO toVO(BalanceConsumeAggDTO agg, Map<String, String> modelNameMap) {
        CreditConsumeRecordVO vo = new CreditConsumeRecordVO();
        vo.setBizTraceId(agg.getRelatedId());
        vo.setBizType(agg.getBizType());
        vo.setBizTypeName(resolveBizTypeName(agg.getBizType(), agg.getBizName()));
        vo.setBizName(agg.getBizName());
        vo.setModelName(resolveModelName(agg.getModelCode(), modelNameMap));
        vo.setCreateTime(agg.getCreateTime());

        BigDecimal change = scale4(agg.getChangeAmount());
        vo.setChangeAmount(change);
        BigDecimal consumed = change.signum() < 0 ? change.negate() : BigDecimal.ZERO;
        vo.setConsumedAmount(scale4(consumed));
        vo.setFrozenAmount(scale4(agg.getFrozenAmount()));
        BigDecimal refund = scale4(agg.getRefundAmount());
        vo.setRefundAmount(refund);
        vo.setHasRefund(refund.signum() > 0);
        vo.setExtraAmount(scale4(agg.getExtraAmount()));
        return vo;
    }

    private Map<String, String> loadModelNames(List<BalanceConsumeAggDTO> aggList) {
        Set<String> modelCodes = new LinkedHashSet<>();
        for (BalanceConsumeAggDTO agg : aggList) {
            modelCodes.addAll(splitModelCodes(agg.getModelCode()));
        }
        if (modelCodes.isEmpty()) {
            return Map.of();
        }
        List<RightHandAiModel> models = rightHandAiModelService.list(Wrappers.<RightHandAiModel>lambdaQuery()
                .in(RightHandAiModel::getModelCode, modelCodes)
                .select(RightHandAiModel::getModelCode, RightHandAiModel::getModelName));
        Map<String, String> modelNameMap = new HashMap<>();
        for (RightHandAiModel model : models) {
            if (StrUtil.isNotBlank(model.getModelCode())) {
                modelNameMap.put(
                        model.getModelCode(), StrUtil.blankToDefault(model.getModelName(), model.getModelCode()));
            }
        }
        return modelNameMap;
    }

    private String resolveModelName(String modelCodeValue, Map<String, String> modelNameMap) {
        Set<String> modelCodes = splitModelCodes(modelCodeValue);
        if (modelCodes.isEmpty()) {
            return null;
        }
        List<String> modelNames = new ArrayList<>();
        for (String modelCode : modelCodes) {
            modelNames.add(modelNameMap.getOrDefault(modelCode, modelCode));
        }
        return String.join("、", modelNames);
    }

    private Set<String> splitModelCodes(String modelCodeValue) {
        Set<String> modelCodes = new LinkedHashSet<>();
        if (StrUtil.isBlank(modelCodeValue)) {
            return modelCodes;
        }
        for (String modelCode : modelCodeValue.split(",")) {
            if (StrUtil.isNotBlank(modelCode)) {
                modelCodes.add(modelCode.trim());
            }
        }
        return modelCodes;
    }

    private String resolveBizTypeName(String bizType, String bizName) {
        if (StrUtil.isNotBlank(bizType) && BIZ_TYPE_NAME.containsKey(bizType)) {
            return BIZ_TYPE_NAME.get(bizType);
        }
        if (StrUtil.isNotBlank(bizName)) {
            return bizName;
        }
        return bizType;
    }

    private BigDecimal scale4(BigDecimal v) {
        if (Objects.isNull(v)) {
            return BigDecimal.ZERO;
        }
        return v.setScale(4, RoundingMode.HALF_UP);
    }
}
