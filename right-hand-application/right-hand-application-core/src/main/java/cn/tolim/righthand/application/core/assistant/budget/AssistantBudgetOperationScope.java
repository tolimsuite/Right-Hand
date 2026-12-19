package cn.tolim.righthand.application.core.assistant.budget;

import cn.tolim.righthand.application.core.assistant.dto.AssistantRequests;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;

@Data
public class AssistantBudgetOperationScope {
    private String operationKind;
    private String toolCode;
    private String modelCode;
    private List<String> capabilityCodes = new ArrayList<>();
    private List<String> mediaTypes = new ArrayList<>();
    private List<AssistantRequests.ContextRef> targetRefs = new ArrayList<>();
    private BigDecimal quotedUpperBound;
    private boolean countsAsIteration;
}
