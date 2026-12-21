package cn.tolim.righthand.mgt.businessscene;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.businessscene.BusinessSceneStorageService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.result.AjaxResult;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(API_PATH + "/funcconfig/entrypoints")
public class BusinessSceneStorageController extends BaseController {
    private final BusinessSceneStorageService service;

    public BusinessSceneStorageController(BusinessSceneStorageService service) {
        this.service = service;
    }

    @GetMapping("/{scene}/storage-policy")
    @PreAuthorize("@ss.hasPermi('right-hand:funcconfig:query')")
    public AjaxResult read(@PathVariable("scene") String scene) {
        return success(service.read(scene));
    }

    @PostMapping("/storage-policy")
    @PreAuthorize("@ss.hasPermi('right-hand:funcconfig:edit')")
    @Log(title = "业务存储配置", businessType = BusinessType.UPDATE)
    public AjaxResult save(@RequestBody BusinessSceneStorageService.Save request) {
        return success(service.save(request, getUsername()));
    }
}
