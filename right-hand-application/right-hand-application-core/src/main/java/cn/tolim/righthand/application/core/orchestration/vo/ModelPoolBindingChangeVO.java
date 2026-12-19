package cn.tolim.righthand.application.core.orchestration.vo;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ModelPoolBindingChangeVO {
    private int requestedModelCount;
    private int requestedPoolCount;
    private int changedPoolCount;
    private int changedRelationCount;
    private int unchangedRelationCount;
    private ModelPoolBindingSnapshotVO snapshot;
}
