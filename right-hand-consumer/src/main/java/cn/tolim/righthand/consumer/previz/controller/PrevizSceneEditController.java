package cn.tolim.righthand.consumer.previz.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.previz.service.PrevizSceneEditService;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.io.IOException;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping(API_PATH + "/user/previz/scene-edit")
@ConditionalOnProperty(prefix = "right-hand.previz.runtime", name = "enabled", havingValue = "true")
public class PrevizSceneEditController {
    private final PrevizSceneEditService edits;

    @Data
    public static class Receipt {
        @NotBlank
        @Pattern(regexp = "[A-Za-z0-9_-]{1,100}")
        private String projectId;

        @NotBlank
        @Pattern(regexp = "[1-9][0-9]{0,18}")
        private String stepId;
    }

    @PostMapping("/receipt")
    public AjaxResult receipt(@Valid @RequestBody Receipt request) throws IOException {
        return AjaxResult.success(
                edits.receipt(SecurityUtils.getUserId(), request.getProjectId(), Long.valueOf(request.getStepId())));
    }
}
