package cn.tolim.righthand.application.core.billing.model;

import java.util.Map;
import lombok.Data;

@Data
public class VideoTokenEstimateRule {

    private String strategy;

    private Integer framesPerSecond;

    private Integer tokenDivisor;

    private Integer autoDurationMaxSeconds;

    private Integer inputVideoMaxSeconds;

    private String fallbackResolution;

    private Integer minimumInputSecondsNumerator;

    private Integer minimumInputSecondsDenominator;

    private Map<String, Map<String, int[]>> dimensions;
}
