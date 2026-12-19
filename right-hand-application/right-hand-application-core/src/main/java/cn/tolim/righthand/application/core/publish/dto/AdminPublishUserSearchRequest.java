package cn.tolim.righthand.application.core.publish.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class AdminPublishUserSearchRequest {

    @NotBlank(message = "请输入搜索关键字")
    private String keyword;
}
