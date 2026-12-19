package cn.tolim.righthand.application.core.upgrade.service;

import cn.tolim.righthand.application.core.upgrade.dto.DeploymentConfigSaveDto;
import cn.tolim.righthand.application.core.upgrade.dto.DeploymentConfigTestDto;
import cn.tolim.righthand.application.core.upgrade.dto.DeploymentConfigVo;
import cn.tolim.righthand.application.core.upgrade.dto.DocLinksVo;
import cn.tolim.righthand.application.core.upgrade.dto.HttpsCertificateUploadDto;
import cn.tolim.righthand.application.core.upgrade.dto.OfficialApiStatusVo;
import cn.tolim.righthand.application.core.upgrade.dto.OfficialGatewaySaveDto;
import cn.tolim.righthand.application.core.upgrade.dto.OfficialGatewaySettingVo;
import cn.tolim.righthand.application.core.upgrade.dto.RollbackRequestDto;
import cn.tolim.righthand.application.core.upgrade.dto.UpdaterLogVo;
import cn.tolim.righthand.application.core.upgrade.dto.UpgradeSourceSaveDto;
import cn.tolim.righthand.application.core.upgrade.dto.UpgradeSourceSettingVo;
import cn.tolim.righthand.application.core.upgrade.dto.UpgradeStatusVo;

public interface ISystemUpgradeService {

    UpgradeStatusVo getStatus(boolean forceRefresh);

    DocLinksVo getDocLinks();

    UpdaterLogVo getUpdaterLogs();

    DeploymentConfigVo getDeploymentConfig();

    String validateDeploymentConfig(DeploymentConfigSaveDto saveDto);

    String applyDeploymentConfig(DeploymentConfigSaveDto saveDto);

    String rollbackDeploymentConfig();

    String testDeploymentConfig(DeploymentConfigTestDto testDto);

    String installHttpsCertificate(HttpsCertificateUploadDto uploadDto);

    String startUpgrade();

    String cancelUpgrade();

    String startUpdaterUpgrade();

    String rollback(RollbackRequestDto requestDto);

    com.alibaba.fastjson2.JSONObject getVersionBackups();

    String saveVersionBackupSettings(UpgradeSourceSaveDto saveDto);

    UpgradeSourceSettingVo getUpgradeSource();

    void saveUpgradeSource(UpgradeSourceSaveDto saveDto);

    OfficialGatewaySettingVo getOfficialGatewaySetting();

    void saveOfficialGateway(OfficialGatewaySaveDto saveDto);

    OfficialApiStatusVo fetchOfficialApi();

    OfficialApiStatusVo applyOfficialApi();
}
