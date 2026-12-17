package com.righthand.skill.service.run;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record SkillRunView(
        long id,
        long skillId,
        long skillVersionId,
        long ownerUserId,
        String modelCode,
        String clientRequestId,
        String input,
        String output,
        String status,
        String billingStatus,
        BigDecimal unitCost,
        BigDecimal actualCost,
        String errorCode,
        String errorMessage,
        Instant createdAt,
        Instant updatedAt,
        int currentStep,
        int totalSteps,
        List<String> missingInputs,
        List<SkillInputValue> inputValues,
        List<SkillRunStepView> steps) {
    public SkillRunView {
        missingInputs = List.copyOf(missingInputs);
        inputValues = List.copyOf(inputValues);
        steps = List.copyOf(steps);
    }
}
