package cn.tolim.righthand.application.core.orchestration.dto;

import java.util.List;
import lombok.Data;

@Data
public class ModelPoolBindingQueryRequest {
    private List<Long> modelIds;

    private boolean summary;
}
