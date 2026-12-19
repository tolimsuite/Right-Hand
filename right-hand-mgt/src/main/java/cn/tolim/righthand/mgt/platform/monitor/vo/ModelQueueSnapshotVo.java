package cn.tolim.righthand.mgt.platform.monitor.vo;

import cn.tolim.righthand.application.core.modelhealth.vo.ModelHealthBoardVO;
import java.util.List;
import lombok.Data;

@Data
public class ModelQueueSnapshotVo {
    private long generatedAt;

    private int globalLimit;

    private long globalRunning;

    private int globalUsagePercent;

    private long totalWaiting;

    private long unassignedProviderWaiting;

    private int userDefaultLimit;

    private int usageWindowHours;

    private List<ModelQueueStatVo> models;

    private List<ProviderQueueStatVo> providers;

    private ModelHealthBoardVO health;
}
