package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.media.service.ConcurrencyConfigValidator;
import cn.tolim.righthand.application.core.model.definition.ModelManagementQueryService;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.domain.dto.RightHandAiProviderStatusRequest;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.poi.ExcelUtil;
import cn.tolim.righthand.mgt.platform.controller.support.AiConfigJsonValidator;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.page.TableDataInfo;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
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

@Slf4j
@RestController
@RequestMapping(API_PATH + "/provider")
public class RightHandAiProviderController extends BaseController {
    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.relay.OfficialRelayService officialRelay;

    @Autowired
    private IRightHandAiProviderService rightHandAiProviderService;

    @Autowired
    private ModelManagementQueryService modelManagement;

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:list')")
    @GetMapping("/management-summary")
    public AjaxResult managementSummary() {
        return success(modelManagement.providers());
    }

    @Autowired
    private ConcurrencyConfigValidator concurrencyConfigValidator;

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:list')")
    @GetMapping("/list")
    public TableDataInfo list(RightHandAiProvider rightHandAiProvider) {
        startPage();
        List<RightHandAiProvider> list = rightHandAiProviderService.selectRightHandAiProviderList(rightHandAiProvider);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:export')")
    @Log(title = "AI大模型服务商(官方渠道)配置", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, RightHandAiProvider rightHandAiProvider) {
        List<RightHandAiProvider> list = rightHandAiProviderService.selectRightHandAiProviderList(rightHandAiProvider);
        ExcelUtil<RightHandAiProvider> util = new ExcelUtil<RightHandAiProvider>(RightHandAiProvider.class);
        util.exportExcel(response, list, "AI大模型服务商(官方渠道)配置数据");
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(rightHandAiProviderService.selectRightHandAiProviderById(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:add')")
    @Log(title = "AI大模型服务商(官方渠道)配置", businessType = BusinessType.INSERT, isSaveRequestData = false)
    @PostMapping
    public AjaxResult add(@RequestBody RightHandAiProvider rightHandAiProvider) {
        if (rightHandAiProvider != null
                && cn.tolim.righthand.application.core.relay.OfficialRelayService.CODE.equals(
                        rightHandAiProvider.getProviderCode()))
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.mgt.platform.controller.right_hand_ai_provider_controller.1"));
        AiConfigJsonValidator.validate(rightHandAiProvider);
        concurrencyConfigValidator.validateProviderSave(rightHandAiProvider);
        log.warn(Messages.get(
                "log.mgt.platform.controller.right_hand_ai_provider_controller.1",
                getUsername(),
                rightHandAiProvider == null ? null : rightHandAiProvider.getProviderCode(),
                rightHandAiProvider == null ? null : rightHandAiProvider.getBaseUrl()));
        return toAjax(rightHandAiProviderService.insertRightHandAiProvider(rightHandAiProvider));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:edit')")
    @Log(title = "AI大模型服务商(官方渠道)配置", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    @PutMapping
    public AjaxResult edit(@RequestBody RightHandAiProvider rightHandAiProvider) {
        RightHandAiProvider old = rightHandAiProvider == null || rightHandAiProvider.getId() == null
                ? null
                : rightHandAiProviderService.selectRightHandAiProviderById(rightHandAiProvider.getId());
        if (old != null
                && cn.tolim.righthand.application.core.relay.OfficialRelayService.CODE.equals(old.getProviderCode())) {
            AiConfigJsonValidator.validate(rightHandAiProvider);
            concurrencyConfigValidator.validateProviderSave(rightHandAiProvider);
            return toAjax(officialRelay.updateProviderSettings(old, rightHandAiProvider, getUsername()));
        }
        if (rightHandAiProvider != null
                && cn.tolim.righthand.application.core.relay.OfficialRelayService.CODE.equals(
                        rightHandAiProvider.getProviderCode()))
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.mgt.platform.controller.right_hand_ai_provider_controller.1"));
        AiConfigJsonValidator.validate(rightHandAiProvider);
        concurrencyConfigValidator.validateProviderSave(rightHandAiProvider);
        if (old != null) {
            boolean apiKeyChanged = rightHandAiProvider.getApiKey() != null
                    && !rightHandAiProvider.getApiKey().isEmpty()
                    && !rightHandAiProvider.getApiKey().equals(old.getApiKey());
            boolean apiSecretChanged = rightHandAiProvider.getApiSecret() != null
                    && !rightHandAiProvider.getApiSecret().isEmpty()
                    && !rightHandAiProvider.getApiSecret().equals(old.getApiSecret());
            boolean baseUrlChanged = rightHandAiProvider.getBaseUrl() != null
                    && !java.util.Objects.equals(rightHandAiProvider.getBaseUrl(), old.getBaseUrl());
            log.warn(Messages.get(
                    "log.mgt.platform.controller.right_hand_ai_provider_controller.2",
                    getUsername(),
                    old.getId(),
                    old.getProviderCode(),
                    baseUrlChanged,
                    old.getBaseUrl(),
                    rightHandAiProvider.getBaseUrl(),
                    apiKeyChanged,
                    apiSecretChanged));
        }
        return toAjax(rightHandAiProviderService.updateRightHandAiProvider(rightHandAiProvider));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:edit')")
    @Log(title = "AI大模型服务商(官方渠道)配置", businessType = BusinessType.UPDATE)
    @PutMapping("/status")
    public AjaxResult updateStatus(@Valid @RequestBody RightHandAiProviderStatusRequest request) {
        log.info(Messages.get(
                "log.mgt.platform.controller.right_hand_ai_provider_controller.3",
                getUsername(),
                request.getId(),
                request.getStatus()));
        return toAjax(rightHandAiProviderService.updateRightHandAiProviderStatus(
                request.getId(), request.getStatus(), getUsername()));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:remove')")
    @Log(title = "AI大模型服务商(官方渠道)配置", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        log.warn(Messages.get(
                "log.mgt.platform.controller.right_hand_ai_provider_controller.4",
                getUsername(),
                java.util.Arrays.toString(ids)));
        for (Long id : ids) rejectReservedProvider(id);
        return toAjax(rightHandAiProviderService.deleteRightHandAiProviderByIds(ids));
    }

    private void rejectReservedProvider(Long id) {
        if (id == null) return;
        RightHandAiProvider provider = rightHandAiProviderService.selectRightHandAiProviderById(id);
        if (provider != null
                && cn.tolim.righthand.application.core.relay.OfficialRelayService.CODE.equals(
                        provider.getProviderCode()))
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.mgt.platform.controller.right_hand_ai_provider_controller.2"));
    }
}
