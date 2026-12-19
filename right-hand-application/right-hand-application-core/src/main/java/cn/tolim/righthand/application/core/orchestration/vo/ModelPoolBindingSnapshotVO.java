package cn.tolim.righthand.application.core.orchestration.vo;

import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ModelPoolBindingSnapshotVO {
    private List<ModelPoolBindingPoolVO> pools;
    private List<ModelPoolBindingModelVO> models;
}
