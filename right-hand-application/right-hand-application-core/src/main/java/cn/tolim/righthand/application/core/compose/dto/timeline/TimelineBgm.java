package cn.tolim.righthand.application.core.compose.dto.timeline;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

@Data
@JsonInclude(JsonInclude.Include.ALWAYS)
public class TimelineBgm {

    private String url;

    private String name;

    private Integer volume;

    private Boolean loop;

    private Boolean fade;
}
