package cn.tolim.righthand.mgt.businessscene;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.businessscene.BusinessEntrypointService;
import cn.tolim.righthand.application.core.businessscene.BusinessSceneComputePolicyService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.result.AjaxResult;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(API_PATH + "/funcconfig/entrypoints")
public class BusinessEntrypointController extends BaseController {
    private final BusinessEntrypointService service;
    private final BusinessSceneComputePolicyService compute;

    public BusinessEntrypointController(BusinessEntrypointService service, BusinessSceneComputePolicyService compute) {
        this.service = service;
        this.compute = compute;
    }

    @GetMapping("/{scene}/compute-pool")
    @PreAuthorize("@ss.hasPermi('right-hand:funcconfig:query')")
    public AjaxResult compute(@PathVariable("scene") String scene) {
        return success(compute.read(scene));
    }

    @PostMapping("/compute-pool")
    @PreAuthorize("@ss.hasPermi('right-hand:funcconfig:edit')")
    @Log(title = "业务场景计算资源池", businessType = BusinessType.UPDATE, isSaveRequestData = false, isSaveResponseData = false)
    public AjaxResult compute(@RequestBody BusinessSceneComputePolicyService.Save input) {
        return success(compute.save(input, getUsername()));
    }

    @GetMapping("/{scene}/options")
    @PreAuthorize("@ss.hasPermi('right-hand:funcconfig:query')")
    public AjaxResult options(@PathVariable("scene") String scene) {
        return success(service.options(scene));
    }

    @GetMapping("/{scene}")
    @PreAuthorize("@ss.hasPermi('right-hand:funcconfig:query')")
    public AjaxResult read(@PathVariable("scene") String scene) {
        return success(service.read(scene));
    }

    @PostMapping
    @PreAuthorize("@ss.hasPermi('right-hand:funcconfig:edit')")
    @Log(title = "业务场景入口绑定", businessType = BusinessType.UPDATE, isSaveRequestData = false, isSaveResponseData = false)
    public AjaxResult save(@RequestBody BusinessEntrypointService.Save input) {
        return success(service.save(input, getUsername()));
    }
}
