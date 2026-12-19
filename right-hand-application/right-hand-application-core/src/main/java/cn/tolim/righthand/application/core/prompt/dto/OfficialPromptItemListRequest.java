package cn.tolim.righthand.application.core.prompt.dto;

import java.util.List;
import lombok.Data;

@Data
public class OfficialPromptItemListRequest {

    private Integer pageNum;

    private Integer pageSize;

    private String categoryCode;

    private List<String> categoryCodes;

    private String keyword;
}
