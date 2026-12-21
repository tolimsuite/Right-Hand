package cn.tolim.righthand.mgt.canvas.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.canvas.model.*;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.integration.crypto.annotation.CryptoIgnore;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping(API_PATH + "/canvas/model")
@RequiredArgsConstructor
public class CanvasModelLibraryAdminController {
    private final CanvasModelLibraryService models;

    @PreAuthorize("@ss.hasPermi('right-hand:canvasModel:list')")
    @PostMapping("/list")
    public AjaxResult list(@Valid @RequestBody CanvasModelLibraryRequests.Query request) {
        return AjaxResult.success(models.list(request, false));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:canvasModel:list')")
    @PostMapping("/categories")
    public AjaxResult categories() {
        return AjaxResult.success(models.categories(false));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:canvasModel:edit')")
    @PostMapping("/category/save")
    @Log(title = "白模分类管理", businessType = BusinessType.UPDATE)
    public AjaxResult category(@Valid @RequestBody CanvasModelLibraryRequests.Category request) {
        return AjaxResult.success((Object) models.category(request));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:canvasModel:query')")
    @PostMapping("/detail")
    public AjaxResult detail(@Valid @RequestBody CanvasModelLibraryRequests.Key request) {
        return AjaxResult.success(models.detail(request.getId()));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:canvasModel:query')")
    @PostMapping("/preview")
    public AjaxResult preview(@Valid @RequestBody CanvasModelLibraryRequests.Key request) {
        return AjaxResult.success(models.preview(request.getId(), false));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:canvasModel:edit')")
    @PostMapping("/edit")
    @Log(title = "白模版本管理", businessType = BusinessType.UPDATE)
    public AjaxResult edit(@Valid @RequestBody CanvasModelLibraryRequests.Edit request) {
        if ("DELETED".equals(request.getStatus()))
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.mgt.canvas.controller.canvas_model_library_admin_controller.1"));
        return AjaxResult.success(models.edit(request));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:canvasModel:remove')")
    @PostMapping("/remove")
    @Log(title = "白模版本管理", businessType = BusinessType.DELETE)
    public AjaxResult remove(@Valid @RequestBody CanvasModelLibraryRequests.Edit request) {
        request.setStatus("DELETED");
        return AjaxResult.success(models.edit(request));
    }

    @CryptoIgnore
    @PreAuthorize("@ss.hasPermi('right-hand:canvasModel:add')")
    @PostMapping("/upload")
    @Log(title = "白模版本上传", businessType = BusinessType.INSERT, isSaveRequestData = false)
    public AjaxResult upload(
            @RequestParam String name,
            @RequestParam String categoryId,
            @RequestParam(required = false) String modelId,
            @RequestParam MultipartFile file,
            @RequestParam MultipartFile thumbnail)
            throws Exception {
        return AjaxResult.success(models.upload(name, categoryId, modelId, file, thumbnail));
    }
}
