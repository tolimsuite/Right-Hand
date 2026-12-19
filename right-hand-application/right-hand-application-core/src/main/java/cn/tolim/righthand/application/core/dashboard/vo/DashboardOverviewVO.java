package cn.tolim.righthand.application.core.dashboard.vo;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class DashboardOverviewVO {

    private Long userTotal;

    private Long userEnabled;

    private Long online;

    private Long projectTotal;

    private Long projectMaking;

    private Long episodeTotal;

    private Long storyboardTotal;

    private Long genTotal;

    private Long genSuccess;

    private Long genProcessing;

    private Long genFailed;
}
