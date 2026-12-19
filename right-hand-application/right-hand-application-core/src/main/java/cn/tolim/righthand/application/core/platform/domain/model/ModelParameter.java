package cn.tolim.righthand.application.core.platform.domain.model;

import java.math.BigDecimal;
import java.util.List;
import lombok.Data;

@Data
public class ModelParameter {
    private String name;
    private String label;
    private String description;
    private String type;
    private String widget;
    private String unit;
    private Boolean required;
    private Object defaultValue;
    private BigDecimal minimum;
    private BigDecimal maximum;
    private BigDecimal step;
    private List<Object> choices;
    private List<ModelParameter> properties;
    private ModelParameter items;
    private List<ModelParameter> alternatives;
    private String materialRole;
    private List<String> formats;
    private BigDecimal minDurationSeconds;
    private BigDecimal maxDurationSeconds;
    private BigDecimal maxTotalDurationSeconds;
    private BigDecimal maxFileSizeMb;
    private Long maxFileSizeBytes;
    private BigDecimal clipDurationSeconds;
}
