package cn.tolim.righthand.consumer.canvas.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.canvas.model.*;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(API_PATH + "/user/canvas/model")
@RequiredArgsConstructor
public class CanvasModelLibraryUserController {
    private final CanvasModelLibraryService models;

    @PostMapping("/list")
    public AjaxResult list(@Valid @RequestBody CanvasModelLibraryRequests.Query request) {
        return AjaxResult.success(models.list(request, true));
    }

    @PostMapping("/categories")
    public AjaxResult categories() {
        return AjaxResult.success(models.categories(true));
    }

    @PostMapping("/preview")
    public AjaxResult preview(@Valid @RequestBody CanvasModelLibraryRequests.Key request) {
        return AjaxResult.success(models.preview(request.getId(), true));
    }

    @PostMapping("/use")
    public AjaxResult use(@Valid @RequestBody CanvasModelLibraryRequests.Use request) {
        return AjaxResult.success(models.use(request, SecurityUtils.getUserId()));
    }

    @PostMapping("/resources/read")
    public AjaxResult resources(@Valid @RequestBody CanvasModelLibraryRequests.Resources request) {
        return AjaxResult.success(models.readResources(request, SecurityUtils.getUserId()));
    }
}
