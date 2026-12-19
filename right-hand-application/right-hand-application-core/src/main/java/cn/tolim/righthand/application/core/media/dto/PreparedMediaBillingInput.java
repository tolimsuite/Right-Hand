package cn.tolim.righthand.application.core.media.dto;

import cn.tolim.righthand.application.core.billing.dto.BillingInput;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;

public record PreparedMediaBillingInput(AiModelConfigVo modelConfig, BillingInput billingInput) {}
