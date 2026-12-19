package cn.tolim.righthand.mgt.platform.controller;

import cn.tolim.righthand.application.core.media.provider.VideoProviderClient;
import cn.tolim.righthand.application.core.media.service.ConcurrencyConfigValidator;
import cn.tolim.righthand.application.core.model.definition.ModelManagementQueryService;
import cn.tolim.righthand.application.core.model.service.IAiModelBusinessService;
import cn.tolim.righthand.application.core.orchestration.IAiOrchestrationService;
import cn.tolim.righthand.application.core.orchestration.dto.ModelPoolBindingChangeRequest;
import cn.tolim.righthand.application.core.orchestration.dto.ModelPoolBindingQueryRequest;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.communal.utils.poi.ExcelUtil;
import cn.tolim.righthand.mgt.platform.controller.support.AiConfigJsonValidator;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.page.TableDataInfo;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/right-hand/right-hand-model")
public class RightHandAiModelController extends BaseController {
    @Autowired
    private IRightHandAiModelService rightHandAiModelService;

    @Autowired
    private ModelManagementQueryService modelManagement;

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:list')")
    @GetMapping("/management-page")
    public AjaxResult managementPage(
            @RequestParam Long providerId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(required = false) String modelType,
            @RequestParam(required = false) String generateMode,
            @RequestParam(required = false) String inputRequirement,
            @RequestParam(required = false) String poolId,
            @RequestParam(required = false) String keyword) {
        return success(modelManagement.page(
                providerId, page, pageSize, modelType, generateMode, inputRequirement, poolId, keyword));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:list')")
    @GetMapping("/management-pools")
    public AjaxResult managementPools(@RequestParam(required = false) List<Long> modelIds) {
        return success(modelManagement.pools(modelIds));
    }

    @Autowired
    private cn.tolim.righthand.application.core.platform.service.support.ModelReferenceGuard modelReferenceGuard;

    @lombok.Data
    public static class ModelReferenceQuery {
        private List<Long> modelIds;
        private String capabilityCode;
        private Integer page = 1;
        private Integer pageSize = 20;
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:remove')")
    @PostMapping("/references")
    @io.swagger.v3.oas.annotations.Operation(summary = "分页查询阻止删除的模型或能力绑定")
    public AjaxResult modelReferences(@RequestBody ModelReferenceQuery request) {
        if (request.getPage() == null || request.getPageSize() == null)
            throw new cn.tolim.righthand.support.exception.ServiceException("分页参数不能为空", 400);
        return success(modelReferenceGuard.page(
                request.getModelIds(), request.getCapabilityCode(), request.getPage(), request.getPageSize()));
    }

    @Autowired
    private List<VideoProviderClient> videoProviderClients;

    @Autowired
    private cn.tolim.righthand.application.core.newapi.NewApiService newApiService;

    @Autowired
    private cn.tolim.righthand.application.core.model.definition.ModelDefinitionService modelDefinitions;

    @Autowired
    private cn.tolim.righthand.application.core.model.definition.ModelProtocolRegistry modelProtocols;

    @Autowired
    private cn.tolim.righthand.application.core.model.definition.ModelMigrationService modelMigration;

    @Autowired
    private cn.tolim.righthand.application.core.model.definition.ModelMigrationJournal migrationJournal;

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:edit') and @ss.hasPermi('right-hand:funcconfig:edit')")
    @GetMapping("/migrations")
    public AjaxResult migrations() {
        return success(migrationJournal.recent());
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:edit') and @ss.hasPermi('right-hand:funcconfig:edit')")
    @PostMapping("/migrations/{id}/rollback")
    @Log(title = "恢复模型迁移配置", businessType = BusinessType.UPDATE)
    public AjaxResult rollbackMigration(@PathVariable Long id) {
        return toAjax(migrationJournal.rollback(id, SecurityUtils.getUsername()));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:edit')")
    @GetMapping("/migration-preview")
    @io.swagger.v3.oas.annotations.Operation(summary = "预检模型身份、能力与配置冲突")
    public AjaxResult migrationPreview() {
        return success(modelMigration.preview());
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:edit') and @ss.hasPermi('right-hand:funcconfig:edit')")
    @PostMapping("/migrate")
    @Log(title = "合并模型能力", businessType = BusinessType.UPDATE)
    @io.swagger.v3.oas.annotations.Operation(
            summary = "按已核验的映射迁移模型",
            description = "校验所有源记录版本及能力覆盖，在同一事务内更新模型、旧标识和业务绑定。")
    public AjaxResult migrate(
            @RequestBody
                    cn.tolim.righthand.application.core.model.definition.ModelMigrationService.MigrationRequest
                            request) {
        return toAjax(modelMigration.apply(request, SecurityUtils.getUsername()));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:list')")
    @GetMapping("/protocol-options")
    @io.swagger.v3.oas.annotations.Operation(summary = "查询模型类型支持的调用协议")
    public AjaxResult protocolOptions(String modelType) {
        return success(modelProtocols.options(modelType));
    }

    @Autowired
    private cn.tolim.righthand.application.core.heart.HeartModelRouteService heartModelRoutes;

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:list')")
    @GetMapping("/heart-routes")
    @io.swagger.v3.oas.annotations.Operation(
            summary = "查询 Heart 网关模型路由",
            description = "读取 Heart 模型注册表中的路由，供模型 SKU 选择 heartRouteKey；不修改 Heart 配置。")
    public AjaxResult heartRoutes(
            @RequestParam(required = false) String routeKey, @RequestParam(required = false) String status) {
        return success(heartModelRoutes.listRoutes(routeKey, status));
    }

    @lombok.Data
    public static class ParameterPreviewRequest {
        private cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition definition;
        private java.util.Map<String, Object> parameters;
    }

    @PreAuthorize("@ss.hasAnyPermi('right-hand:right-hand-model:add,right-hand:right-hand-model:edit')")
    @PostMapping("/parameter-preview")
    @io.swagger.v3.oas.annotations.Operation(summary = "校验模型参数表单", description = "仅运行参数约束，不提交生成任务或产生费用。")
    public AjaxResult parameterPreview(@RequestBody ParameterPreviewRequest request) {
        return success(modelDefinitions.preview(request.getDefinition(), request.getParameters()));
    }

    @Autowired
    private IRightHandAiProviderService rightHandAiProviderService;

    @Autowired
    private cn.tolim.righthand.application.core.model.service.ModelSkuCoverageService skuCoverageService;

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:edit')")
    @PostMapping("/sku-coverage")
    @io.swagger.v3.oas.annotations.Operation(
            summary = "检查模型能力与SKU覆盖",
            description = "只读检查当前草稿的有限计费组合，返回缺价组合、条件冲突与待核验项；不创建价格或任务。")
    public AjaxResult skuCoverage(@RequestBody RightHandAiModel draft) {
        RightHandAiModel effective = new RightHandAiModel();
        if (draft.getId() != null) {
            RightHandAiModel current = rightHandAiModelService.selectRightHandAiModelById(draft.getId());
            if (current == null) throw new cn.tolim.righthand.support.exception.ServiceException("模型不存在");
            cn.hutool.core.bean.BeanUtil.copyProperties(current, effective);
        }
        String priorCapability = effective.getCapabilityJson();
        String priorBilling = effective.getBillingRuleJson();
        cn.hutool.core.bean.BeanUtil.copyProperties(
                draft,
                effective,
                cn.hutool.core.bean.copier.CopyOptions.create().setIgnoreNullValue(true));
        effective.setCapabilityJson(
                cn.tolim.righthand.application.core.platform.service.support.ModelConfigurationMerge.merge(
                        priorCapability, draft.getCapabilityJson()));
        effective.setBillingRuleJson(
                cn.tolim.righthand.application.core.platform.service.support.ModelConfigurationMerge.merge(
                        priorBilling, draft.getBillingRuleJson()));
        return AjaxResult.success(skuCoverageService.inspect(effective));
    }

    @Autowired
    private ConcurrencyConfigValidator concurrencyConfigValidator;

    @Autowired
    private IAiModelBusinessService aiModelBusinessService;

    @Autowired
    private IAiOrchestrationService orchestrationService;

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:list')")
    @GetMapping("/listByFunc")
    public AjaxResult listByFunc(String funcCode) {
        return success(aiModelBusinessService.listAvailableModelsByFuncCode(funcCode));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:list')")
    @GetMapping("/realModelOverview")
    public AjaxResult realModelOverview(String keyword) {
        return success(rightHandAiModelService.selectRealModelOverview(keyword));
    }

    @PreAuthorize(
            "@ss.hasAnyPermi('right-hand:funcconfig:query,right-hand:funcconfig:list,right-hand:funcconfig:edit,right-hand:right-hand-model:list')")
    @PostMapping("/pool-bindings/query")
    @io.swagger.v3.oas.annotations.Operation(summary = "查询模型池绑定关系", description = "返回有效模型、模型池及当前有序绑定关系；模型列表为空时查询全部模型。")
    public AjaxResult getModelPoolBindings(@RequestBody(required = false) ModelPoolBindingQueryRequest request) {
        return success(orchestrationService.getModelPoolBindings(request));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:funcconfig:edit')")
    @Log(title = "模型批量绑定模型池", businessType = BusinessType.UPDATE)
    @PostMapping("/pool-bindings/bind")
    @io.swagger.v3.oas.annotations.Operation(
            summary = "批量绑定模型池",
            description = "按模型池事务更新有序模型关系；重复绑定保持幂等，不修改模型能力、SKU、价格或状态。")
    public AjaxResult bindModelsToPools(@RequestBody ModelPoolBindingChangeRequest request) {
        return success(orchestrationService.bindModelsToPools(request, SecurityUtils.getUsername()));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:funcconfig:edit')")
    @Log(title = "模型批量移出模型池", businessType = BusinessType.UPDATE)
    @PostMapping("/pool-bindings/unbind")
    @io.swagger.v3.oas.annotations.Operation(
            summary = "批量移出模型池",
            description = "按模型池事务移除关系；重复移除保持幂等，启用模型池不得被清空，活动引用仍受统一编排校验保护。")
    public AjaxResult unbindModelsFromPools(@RequestBody ModelPoolBindingChangeRequest request) {
        return success(orchestrationService.unbindModelsFromPools(request, SecurityUtils.getUsername()));
    }

    @Autowired
    private cn.tolim.righthand.application.core.orchestration.ModelPoolRemovalPreviewService removalPreviewService;

    @PreAuthorize("@ss.hasPermi('right-hand:funcconfig:edit')")
    @PostMapping("/pool-bindings/removal-preview")
    @io.swagger.v3.oas.annotations.Operation(
            summary = "预览移出模型的业务引用",
            description = "只读返回各业务池的智能体、矩阵和项目引用数量，以及保留在池中的可用替代文本模型；不调用模型，不修改配置。")
    public AjaxResult previewModelPoolRemoval(@RequestBody ModelPoolBindingChangeRequest request) {
        return success(removalPreviewService.preview(request));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:list')")
    @GetMapping("/list")
    public TableDataInfo list(RightHandAiModel rightHandAiModel) {
        startPage();
        List<RightHandAiModel> list = rightHandAiModelService.selectRightHandAiModelList(rightHandAiModel);
        modelDefinitions.preload(list);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:export')")
    @Log(title = "AI底层模型配置与算力计费", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, RightHandAiModel rightHandAiModel) {
        List<RightHandAiModel> list = rightHandAiModelService.selectRightHandAiModelList(rightHandAiModel);
        ExcelUtil<RightHandAiModel> util = new ExcelUtil<RightHandAiModel>(RightHandAiModel.class);
        util.exportExcel(response, list, "AI底层模型配置与算力计费数据");
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(modelDefinitions.detail(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:add')")
    @Log(title = "AI底层模型配置与算力计费", businessType = BusinessType.INSERT, excludeParamNames = "dedicatedApiKey")
    @PostMapping
    public AjaxResult add(@RequestBody RightHandAiModel rightHandAiModel) {
        checkBusinessBindingPermission(rightHandAiModel);
        validateModelConfiguration(rightHandAiModel);
        concurrencyConfigValidator.validateModelSave(rightHandAiModel);
        RightHandAiProvider provider =
                rightHandAiProviderService.selectRightHandAiProviderById(rightHandAiModel.getProviderId());
        if (provider != null && "NEW_API".equals(provider.getIntegrationType())) {
            newApiService.verifyManualModel(rightHandAiModel);
        }
        return toAjax(modelDefinitions.save(rightHandAiModel, true));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:edit')")
    @Log(title = "AI底层模型配置与算力计费", businessType = BusinessType.UPDATE, excludeParamNames = "dedicatedApiKey")
    @PutMapping
    public AjaxResult edit(@RequestBody RightHandAiModel rightHandAiModel) {
        checkBusinessBindingPermission(rightHandAiModel);
        if (rightHandAiModel.getConfigVersion() == null) {
            throw new cn.tolim.righthand.support.exception.ServiceException("请刷新后保存配置");
        }
        RightHandAiModel current = rightHandAiModelService.selectRightHandAiModelById(rightHandAiModel.getId());
        if (current == null) {
            throw new cn.tolim.righthand.support.exception.ServiceException("模型不存在");
        }
        if (!java.util.Objects.equals(current.getConfigVersion(), rightHandAiModel.getConfigVersion())) {
            throw new cn.tolim.righthand.support.exception.ServiceException("配置已更新请刷新");
        }
        if (modelDefinitions.isUnchanged(rightHandAiModel)) {
            return cn.tolim.righthand.support.result.AjaxResult.success("配置未变化");
        }
        RightHandAiModel effective = new RightHandAiModel();
        cn.hutool.core.bean.BeanUtil.copyProperties(current, effective);
        cn.hutool.core.bean.BeanUtil.copyProperties(
                rightHandAiModel,
                effective,
                cn.hutool.core.bean.copier.CopyOptions.create().setIgnoreNullValue(true));
        effective.setCapabilityJson(
                cn.tolim.righthand.application.core.platform.service.support.ModelConfigurationMerge.merge(
                        current.getCapabilityJson(), rightHandAiModel.getCapabilityJson()));
        effective.setBillingRuleJson(
                cn.tolim.righthand.application.core.platform.service.support.ModelConfigurationMerge.merge(
                        current.getBillingRuleJson(), rightHandAiModel.getBillingRuleJson()));
        if (rightHandAiModel.getModelCode() == null) rightHandAiModel.setModelCode(current.getModelCode());
        validateModelConfiguration(effective);
        concurrencyConfigValidator.validateModelSave(effective);
        return toAjax(modelDefinitions.save(rightHandAiModel, false));
    }

    private void checkBusinessBindingPermission(RightHandAiModel model) {
        if (model.getBusinessBindings() != null && !SecurityUtils.hasPermi("right-hand:funcconfig:edit")) {
            throw new cn.tolim.righthand.support.exception.ServiceException("没有修改业务绑定的权限");
        }
    }

    private void validateModelConfiguration(RightHandAiModel model) {
        String providerCode = resolveProviderCode(model);
        AiConfigJsonValidator.validate(
                model,
                providerCode,
                protocol -> videoProviderClients.stream()
                        .anyMatch(client -> client.supportsProviderCode(providerCode)
                                && client.supportsProtocol(protocol)
                                && client.supportsReferenceAudioInput()));
        officialAudioConfigurationValidator.validate(model, providerCode);
    }

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.media.provider.audio.OfficialAudioConfigurationValidator
            officialAudioConfigurationValidator;

    private String resolveProviderCode(RightHandAiModel model) {
        if (model == null) {
            return null;
        }
        Long providerId = model.getProviderId();
        if (providerId == null && model.getId() != null) {
            RightHandAiModel persisted = rightHandAiModelService.selectRightHandAiModelById(model.getId());
            providerId = persisted == null ? null : persisted.getProviderId();
        }
        if (providerId == null) {
            return null;
        }
        RightHandAiProvider provider = rightHandAiProviderService.selectRightHandAiProviderById(providerId);
        return provider == null ? null : provider.getProviderCode();
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:remove')")
    @Log(title = "AI底层模型配置与算力计费", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        return toAjax(orchestrationService.deleteModelsIfUnreferenced(ids, SecurityUtils.getUsername()));
    }
}
