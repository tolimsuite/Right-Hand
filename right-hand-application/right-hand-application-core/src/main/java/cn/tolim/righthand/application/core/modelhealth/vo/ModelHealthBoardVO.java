package cn.tolim.righthand.application.core.modelhealth.vo;

import java.io.Serializable;
import java.util.List;
import lombok.Data;

@Data
public class ModelHealthBoardVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Integer total;

    private Integer pageNum;

    private Integer pageSize;

    private String trendPeriod;

    private String lastUpdated;

    private String overallStatus;

    private String overallStatusText;

    private Integer operationalCount;

    private Integer degradedCount;

    private Integer errorCount;

    private Integer noDataCount;

    private List<ModelHealthTimelineVO> providerTimelines;
}
