package cn.tolim.righthand.application.core.rps.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import lombok.Data;

@Data
public class ExpectedAppearanceItem {

    private Integer id;

    private String name;

    @JsonAlias("change_reason")
    private String changeReason;
}
