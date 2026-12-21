package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.platform.service.LocalStorageRootService;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping(API_PATH + "/config/local-storage")
public class LocalStorageRootController {
    private final LocalStorageRootService storage;

    public record Save(@NotBlank String root, @NotBlank String expectedDigest) {}

    @GetMapping
    @PreAuthorize("@ss.hasPermi('right-hand-config:right-hand-config:list')")
    public AjaxResult detail() {
        return AjaxResult.success(storage.detail());
    }

    @PostMapping
    @PreAuthorize("@ss.hasPermi('right-hand-config:right-hand-config:edit')")
    public AjaxResult save(@Valid @RequestBody Save request) {
        return AjaxResult.success(storage.save(request.root(), request.expectedDigest(), SecurityUtils.getUsername()));
    }
}
