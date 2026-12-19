package cn.tolim.righthand.application.core.generation.service;

import java.math.BigDecimal;
import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class GenerationInvocationContext {
    Long userId;
    String systemPrompt;
    Boolean structuredOutputEnabled;
    String businessFuncCode;
    Long bizTaskId;
    String bizTaskType;
    String callId;
    String callIdentity;
    Boolean billingExempt;
    BigDecimal authorizedPreHoldCap;

    public static GenerationInvocationContext user(Long userId) {
        return GenerationInvocationContext.builder().userId(userId).build();
    }
}
