package cn.tolim.righthand.application.core.orchestration.dto;

import java.util.List;
import lombok.Data;

@Data
public class ModelPoolBindingChangeRequest {
    private List<Long> modelIds;

    private List<Long> poolIds;

    private List<ModelPoolCapabilitySelection> capabilitySelections;

    private java.util.Map<Long, String> poolReplacementCodes;
}
