package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.upgrade.dto.DeploymentConfigSaveDto;
import cn.tolim.righthand.application.core.upgrade.dto.DeploymentConfigTestDto;
import cn.tolim.righthand.application.core.upgrade.dto.HttpsCertificateUploadDto;
import cn.tolim.righthand.application.core.upgrade.dto.OfficialGatewaySaveDto;
import cn.tolim.righthand.application.core.upgrade.dto.RollbackRequestDto;
import cn.tolim.righthand.application.core.upgrade.dto.UpgradeSourceSaveDto;
import cn.tolim.righthand.application.core.upgrade.service.IOfficialAssetsService;
import cn.tolim.righthand.application.core.upgrade.service.ISystemUpgradeService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.constant.HttpStatus;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping(API_PATH + "/config/upgrade")
public class SystemUpgradeController extends BaseController {

    @Autowired
    private ISystemUpgradeService systemUpgradeService;

    @Autowired
    private IOfficialAssetsService officialAssetsService;

    @GetMapping("/official-assets/status")
    @PreAuthorize("@ss.hasPermi('right-hand-config:upgrade:list')")
    public AjaxResult officialAssetsStatus() {
        return success(officialAssetsService.getStatus());
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:upgrade:assets')")
    @Log(title = "官方资源初始化", businessType = BusinessType.IMPORT)
    @PostMapping("/official-assets/install")
    public AjaxResult installOfficialAssets(@RequestParam("file") MultipartFile file) {
        return AjaxResult.success(
                Messages.get("message.mgt.platform.controller.system_upgrade_controller.1"),
                officialAssetsService.install(file));
    }

    @GetMapping("/status")
    @PreAuthorize("@ss.hasPermi('right-hand-config:upgrade:list')")
    public AjaxResult status() {
        return success(systemUpgradeService.getStatus(false));
    }

    @PostMapping("/check")
    @PreAuthorize("@ss.hasPermi('right-hand-config:upgrade:list')")
    public AjaxResult check() {
        return success(systemUpgradeService.getStatus(true));
    }

    @GetMapping("/doc-links")
    @PreAuthorize("@ss.hasPermi('right-hand-config:upgrade:list')")
    public AjaxResult docLinks() {
        return success(systemUpgradeService.getDocLinks());
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:upgrade:start')")
    @Log(title = "系统升级", businessType = BusinessType.UPDATE)
    @PostMapping("/start")
    public AjaxResult start() {
        return AjaxResult.success(systemUpgradeService.startUpgrade());
    }

    @PreAuthorize("@ss.hasAnyPermi('right-hand-config:upgrade:start,right-hand-config:upgrade:rollback')")
    @Log(title = "取消系统升级", businessType = BusinessType.UPDATE)
    @PostMapping("/cancel")
    public AjaxResult cancel() {
        return AjaxResult.success(systemUpgradeService.cancelUpgrade());
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:upgrade:updater')")
    @Log(title = "升级器在线升级", businessType = BusinessType.UPDATE)
    @PostMapping("/updater/upgrade")
    public AjaxResult upgradeUpdater() {
        return AjaxResult.success(systemUpgradeService.startUpdaterUpgrade());
    }

    @GetMapping("/updater/logs")
    @PreAuthorize("@ss.hasPermi('right-hand-config:upgrade:list')")
    public AjaxResult updaterLogs() {
        return success(systemUpgradeService.getUpdaterLogs());
    }

    @GetMapping("/deployment-config")
    @PreAuthorize("@ss.hasPermi('right-hand-config:upgrade:list')")
    public AjaxResult deploymentConfig() {
        return success(systemUpgradeService.getDeploymentConfig());
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:upgrade:source')")
    @Log(title = "部署配置校验", businessType = BusinessType.UPDATE)
    @PostMapping("/deployment-config/validate")
    public AjaxResult validateDeploymentConfig(@RequestBody DeploymentConfigSaveDto saveDto) {
        return AjaxResult.success(systemUpgradeService.validateDeploymentConfig(saveDto));
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:upgrade:source')")
    @Log(title = "部署配置应用", businessType = BusinessType.UPDATE)
    @PostMapping("/deployment-config/apply")
    public ResponseEntity<AjaxResult> applyDeploymentConfig(@RequestBody DeploymentConfigSaveDto saveDto) {
        try {
            return ResponseEntity.ok(AjaxResult.success(systemUpgradeService.applyDeploymentConfig(saveDto)));
        } catch (ServiceException ex) {
            if (Integer.valueOf(HttpStatus.BAD_REQUEST).equals(ex.getCode())) {
                return ResponseEntity.badRequest().body(AjaxResult.error(HttpStatus.BAD_REQUEST, ex.getMessage()));
            }
            throw ex;
        }
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:upgrade:source')")
    @Log(title = "部署配置恢复", businessType = BusinessType.UPDATE)
    @PostMapping("/deployment-config/rollback")
    public AjaxResult rollbackDeploymentConfig() {
        return AjaxResult.success(systemUpgradeService.rollbackDeploymentConfig());
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:upgrade:source')")
    @PostMapping("/deployment-config/test")
    public AjaxResult testDeploymentConfig(@RequestBody DeploymentConfigTestDto testDto) {
        return AjaxResult.success(systemUpgradeService.testDeploymentConfig(testDto));
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:upgrade:source')")
    @Log(title = "HTTPS证书安装", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    @PostMapping("/deployment-config/certificate")
    public AjaxResult installHttpsCertificate(@ModelAttribute HttpsCertificateUploadDto uploadDto) {
        return AjaxResult.success(systemUpgradeService.installHttpsCertificate(uploadDto));
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:upgrade:rollback')")
    @Log(title = "系统版本回退", businessType = BusinessType.UPDATE)
    @PostMapping("/rollback")
    public AjaxResult rollback(@RequestBody RollbackRequestDto requestDto) {
        return AjaxResult.success(systemUpgradeService.rollback(requestDto));
    }

    @PreAuthorize("@ss.hasAnyPermi('right-hand-config:upgrade:source,right-hand-config:upgrade:rollback')")
    @GetMapping("/backups")
    public AjaxResult versionBackups() {
        return AjaxResult.success(systemUpgradeService.getVersionBackups());
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:upgrade:source')")
    @PostMapping("/backups/settings")
    public AjaxResult saveVersionBackupSettings(@RequestBody UpgradeSourceSaveDto saveDto) {
        return AjaxResult.success(systemUpgradeService.saveVersionBackupSettings(saveDto));
    }

    @GetMapping("/source")
    @PreAuthorize("@ss.hasPermi('right-hand-config:upgrade:list')")
    public AjaxResult getSource() {
        return success(systemUpgradeService.getUpgradeSource());
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:upgrade:source')")
    @Log(title = "升级源配置", businessType = BusinessType.UPDATE)
    @PostMapping("/source")
    public AjaxResult saveSource(@RequestBody UpgradeSourceSaveDto saveDto) {
        systemUpgradeService.saveUpgradeSource(saveDto);
        return AjaxResult.success(Messages.get("message.consumer.projectgenconfig.project_gen_config_controller.1"));
    }

    @GetMapping("/official-gateway")
    @PreAuthorize("@ss.hasPermi('right-hand-config:upgrade:list')")
    public AjaxResult getOfficialGateway() {
        return success(systemUpgradeService.getOfficialGatewaySetting());
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:upgrade:gateway')")
    @Log(title = "官方统一网关", businessType = BusinessType.UPDATE)
    @PostMapping("/official-gateway")
    public AjaxResult saveOfficialGateway(@RequestBody OfficialGatewaySaveDto saveDto) {
        systemUpgradeService.saveOfficialGateway(saveDto);
        return AjaxResult.success(Messages.get("message.consumer.projectgenconfig.project_gen_config_controller.1"));
    }

    @PostMapping("/official-api/fetch")
    @PreAuthorize("@ss.hasPermi('right-hand-config:upgrade:list')")
    public AjaxResult fetchOfficialApi() {
        return success(systemUpgradeService.fetchOfficialApi());
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:upgrade:official')")
    @Log(title = "官方API地址同步", businessType = BusinessType.UPDATE)
    @PostMapping("/official-api/apply")
    public AjaxResult applyOfficialApi() {
        return success(systemUpgradeService.applyOfficialApi());
    }
}
