package cn.tolim.righthand.communal.integration.oss.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.communal.integration.oss.config.OssConfigManager;
import cn.tolim.righthand.communal.integration.oss.core.OssTemplate;
import cn.tolim.righthand.communal.integration.oss.vo.OssUploadLimitsVO;
import cn.tolim.righthand.support.result.AjaxResult;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/oss/config")
public class OssConfigController {
    @Autowired
    private OssTemplate ossTemplate;

    @Autowired
    private OssConfigManager ossConfigManager;

    @PreAuthorize("@ss.hasPermi('oss:config:refresh')")
    @PostMapping("/refresh")
    public AjaxResult refresh() {
        ossConfigManager.synchronizeConfig();
        return AjaxResult.success();
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/status")
    public AjaxResult getConfigurationStatus() {
        return AjaxResult.success(ossConfigManager.getConfigurationStatus());
    }

    @PreAuthorize("@ss.hasPermi('oss:config:query')")
    @GetMapping("/current")
    public AjaxResult getCurrentConfig() {
        Map<String, String> config = ossTemplate.getCurrentConfig();
        AjaxResult ajax = AjaxResult.success();
        ajax.put("data", config);
        return ajax;
    }

    @GetMapping("/upload-limits")
    public AjaxResult getUploadLimits() {
        OssUploadLimitsVO data = ossTemplate.getUploadLimits();
        AjaxResult ajax = AjaxResult.success();
        ajax.put("data", data);
        return ajax;
    }
}
