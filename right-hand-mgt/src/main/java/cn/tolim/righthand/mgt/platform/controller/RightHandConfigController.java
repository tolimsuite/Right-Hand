package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandConfig;
import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.poi.ExcelUtil;
import cn.tolim.righthand.mgt.config.ConfigSecretMask;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.page.TableDataInfo;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/config/config")
public class RightHandConfigController extends BaseController {
    @Autowired
    private IRightHandConfigService rightHandConfigService;

    @Autowired
    private cn.tolim.righthand.communal.integration.core.service.RealtimeOriginSettings realtimeOrigins;

    @org.springframework.beans.factory.annotation.Value("${canvas.websocket.allowed-origins:}")
    private String realtimeEnvironmentDefault;

    @PreAuthorize("@ss.hasPermi('right-hand-config:right-hand-config:list')")
    @GetMapping("/realtime-origins")
    public AjaxResult realtimeOrigins() {
        return success(java.util.Map.of(
                "origins", realtimeOrigins.editorOrigins(realtimeEnvironmentDefault), "cacheSeconds", 5));
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:right-hand-config:list')")
    @GetMapping("/list")
    public TableDataInfo list(RightHandConfig rightHandConfig) {
        startPage();
        rightHandConfig.setConfigValue(null);
        List<RightHandConfig> list = rightHandConfigService.selectRightHandConfigList(rightHandConfig);
        for (RightHandConfig item : list) {
            maskSecretInPlace(item);
        }
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:right-hand-config:export')")
    @Log(title = "配置信息", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, RightHandConfig rightHandConfig) {
        rightHandConfig.setConfigValue(null);
        List<RightHandConfig> list = rightHandConfigService.selectRightHandConfigList(rightHandConfig);
        list.forEach(this::maskSecretInPlace);
        ExcelUtil<RightHandConfig> util = new ExcelUtil<RightHandConfig>(RightHandConfig.class);
        util.exportExcel(response, list, "配置信息数据");
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:right-hand-config:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        RightHandConfig config = rightHandConfigService.selectRightHandConfigById(id);
        maskSecretInPlace(config);
        return success(config);
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:right-hand-config:add')")
    @Log(title = "配置信息", businessType = BusinessType.INSERT, isSaveRequestData = false)
    @PostMapping
    public AjaxResult add(@RequestBody RightHandConfig rightHandConfig) {
        return toAjax(rightHandConfigService.insertRightHandConfig(rightHandConfig));
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:right-hand-config:edit')")
    @Log(title = "配置信息", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    @PutMapping
    public AjaxResult edit(@RequestBody RightHandConfig rightHandConfig) {
        if (rightHandConfig != null && rightHandConfig.getId() != null) {
            RightHandConfig existing = rightHandConfigService.selectRightHandConfigById(rightHandConfig.getId());
            if (existing != null && isSecretConfig(existing.getConfigName())) {
                rightHandConfig.setConfigName(existing.getConfigName());
                if (isMaskedSecretSubmission(rightHandConfig.getConfigValue(), existing.getConfigValue())) {
                    rightHandConfig.setConfigValue(existing.getConfigValue());
                }
            }
        }
        return toAjax(rightHandConfigService.updateRightHandConfig(rightHandConfig));
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:right-hand-config:remove')")
    @Log(title = "配置信息", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        return toAjax(rightHandConfigService.deleteRightHandConfigByIds(ids));
    }

    private static final java.util.List<String> SECRET_NAME_KEYWORDS = java.util.List.of(
            "secret",
            "password",
            "passwd",
            "pwd",
            "accesskey",
            "apikey",
            "api_key",
            "privatekey",
            "private_key",
            "token",
            "appsecret",
            "signkey",
            "mchkey",
            "encodingaeskey",
            "encoding_aes_key",
            "aeskey",
            "aes_key",
            "access_key",
            "access_code",
            "accesscode",
            "sign_key",
            "api-key",
            "credential");

    private boolean isSecretConfig(String configName) {
        if (StrUtil.isBlank(configName)) {
            return false;
        }
        String lower = configName.trim().toLowerCase(java.util.Locale.ROOT);
        for (String kw : SECRET_NAME_KEYWORDS) {
            if (lower.contains(kw)) {
                return true;
            }
        }
        return false;
    }

    private boolean isMaskedSecretSubmission(String submitted, String stored) {
        return Objects.equals(submitted, ConfigSecretMask.display(stored))
                || ConfigSecretMask.matches(submitted, stored);
    }

    private void maskSecretInPlace(RightHandConfig item) {
        if (item != null && isSecretConfig(item.getConfigName())) {
            item.setConfigValue(ConfigSecretMask.display(item.getConfigValue()));
        }
    }
}
