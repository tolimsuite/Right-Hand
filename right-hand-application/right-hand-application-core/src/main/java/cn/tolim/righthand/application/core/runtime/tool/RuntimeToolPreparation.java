package cn.tolim.righthand.application.core.runtime.tool;

import cn.tolim.righthand.application.core.assistant.budget.AssistantBudgetOperationScope;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RuntimeToolPreparation {
    private String preparedPayloadJson;
    private RuntimeToolBillingIntent billingIntent;
    private AssistantBudgetOperationScope operationScope;
}
