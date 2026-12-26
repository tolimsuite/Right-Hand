package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.heart.HeartModelCapabilityHydrator;
import cn.tolim.righthand.application.core.media.service.ConcurrencyConfigValidator;
import cn.tolim.righthand.application.core.model.definition.ModelManagementQueryService;
import cn.tolim.righthand.application.core.model.definition.ModelParameterPreviewRequest;
import cn.tolim.righthand.application.core.model.service.IAiModelBusinessService;
import cn.tolim.righthand.application.core.orchestration.IAiOrchestrationService;
import cn.tolim.righthand.application.core.orchestration.dto.ModelPoolBindingChangeRequest;
import cn.tolim.righthand.application.core.orchestration.dto.ModelPoolBindingQueryRequest;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.communal.utils.poi.ExcelUtil;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.page.TableDataInfo;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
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
@RequestMapping(API_PATH + "/model")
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
    @io.swagger.v3.oas.annotations.Operation(summary = "Paginates model or capability bindings that prevent deletion")
    public AjaxResult modelReferences(@RequestBody ModelReferenceQuery request) {
        if (request.getPage() == null || request.getPageSize() == null)
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.mgt.platform.controller.right_hand_ai_model_controller.1"), 400);
        return success(modelReferenceGuard.page(
                request.getModelIds(), request.getCapabilityCode(), request.getPage(), request.getPageSize()));
    }

    @Autowired
    private cn.tolim.righthand.application.core.model.definition.ModelDefinitionService modelDefinitions;

    @Autowired
    private cn.tolim.righthand.application.core.heart.HeartModelRouteService heartModelRoutes;

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:list')")
    @GetMapping("/heart-routes")
    @io.swagger.v3.oas.annotations.Operation(
            summary = "Query Heart gateway model routes",
            description =
                    "Reads routes from the Heart model registry so model SKUs can select a heartRouteKey; does not modify Heart configuration.")
    public AjaxResult heartRoutes(
            @RequestParam(required = false) String routeKey, @RequestParam(required = false) String status) {
        return success(heartModelRoutes.listRoutes(routeKey, status));
    }

    @Autowired
    private cn.tolim.righthand.application.core.heart.HeartRegistrySyncService heartRegistrySyncService;

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:list')")
    @GetMapping("/heart-registry-sync")
    @io.swagger.v3.oas.annotations.Operation(
            summary = "Compare the Heart registry version with the last recorded sync baseline",
            description =
                    "Read-only version comparison and added/changed/removed diff against the last recorded Heart registry baseline; does not modify RightHand models.")
    public AjaxResult heartRegistrySync() {
        return success(heartRegistrySyncService.status());
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:edit')")
    @PostMapping("/heart-registry-sync/confirm")
    @io.swagger.v3.oas.annotations.Operation(
            summary = "Record the current Heart registry version as the sync baseline",
            description =
                    "Stores the Heart registry version and per-route digests in right_hand_config; never changes RightHand model business fields.")
    public AjaxResult confirmHeartRegistrySync() {
        return success(heartRegistrySyncService.confirm());
    }

    @Autowired
    private cn.tolim.righthand.application.core.model.service.ModelSkuCoverageService skuCoverageService;

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:edit')")
    @PostMapping("/sku-coverage")
    @io.swagger.v3.oas.annotations.Operation(
            summary = "Checks model capabilities and SKU coverage",
            description =
                    "Read-only check of bounded billing combinations for the current draft, returning unpriced combinations, condition conflicts, and items pending verification; does not create prices or tasks.")
    public AjaxResult skuCoverage(@RequestBody RightHandAiModel draft) {
        RightHandAiModel effective = new RightHandAiModel();
        if (draft.getId() != null) {
            RightHandAiModel current = rightHandAiModelService.selectRightHandAiModelById(draft.getId());
            if (current == null)
                throw new cn.tolim.righthand.support.exception.ServiceException(
                        Messages.get("error.application_core.canvas.model.canvas_model_library_service.2"));
            cn.hutool.core.bean.BeanUtil.copyProperties(current, effective);
        }
        String priorBilling = effective.getBillingRuleJson();
        cn.hutool.core.bean.BeanUtil.copyProperties(
                draft,
                effective,
                cn.hutool.core.bean.copier.CopyOptions.create().setIgnoreNullValue(true));
        effective.setBillingRuleJson(
                cn.tolim.righthand.application.core.platform.service.support.ModelConfigurationMerge.merge(
                        priorBilling, draft.getBillingRuleJson()));
        modelCapabilities.hydrate(effective);
        return AjaxResult.success(skuCoverageService.inspect(effective));
    }

    @Autowired
    private ConcurrencyConfigValidator concurrencyConfigValidator;

    @Autowired
    private IAiModelBusinessService aiModelBusinessService;

    @Autowired
    private IAiOrchestrationService orchestrationService;

    @Autowired
    private HeartModelCapabilityHydrator modelCapabilities;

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
    @io.swagger.v3.oas.annotations.Operation(
            summary = "Queries model pool binding relationships",
            description =
                    "Returns active models, model pools, and current ordered bindings; queries all models when the model list is empty.")
    public AjaxResult getModelPoolBindings(@RequestBody(required = false) ModelPoolBindingQueryRequest request) {
        return success(orchestrationService.getModelPoolBindings(request));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:funcconfig:edit')")
    @Log(title = "模型批量绑定模型池", businessType = BusinessType.UPDATE)
    @PostMapping("/pool-bindings/bind")
    @io.swagger.v3.oas.annotations.Operation(
            summary = "Batch bind model pools",
            description =
                    "Updates ordered model relationships transactionally per model pool; duplicate bindings remain idempotent and do not modify model capabilities, SKU, pricing, or status.")
    public AjaxResult bindModelsToPools(@RequestBody ModelPoolBindingChangeRequest request) {
        return success(orchestrationService.bindModelsToPools(request, SecurityUtils.getUsername()));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:funcconfig:edit')")
    @Log(title = "模型批量移出模型池", businessType = BusinessType.UPDATE)
    @PostMapping("/pool-bindings/unbind")
    @io.swagger.v3.oas.annotations.Operation(
            summary = "Removes models from a model pool in bulk",
            description =
                    "Removes relations per model pool in a transaction; repeated removals are idempotent, enabled model pools cannot be emptied, and active references remain protected by unified orchestration validation.")
    public AjaxResult unbindModelsFromPools(@RequestBody ModelPoolBindingChangeRequest request) {
        return success(orchestrationService.unbindModelsFromPools(request, SecurityUtils.getUsername()));
    }

    @Autowired
    private cn.tolim.righthand.application.core.orchestration.ModelPoolRemovalPreviewService removalPreviewService;

    @PreAuthorize("@ss.hasPermi('right-hand:funcconfig:edit')")
    @PostMapping("/pool-bindings/removal-preview")
    @io.swagger.v3.oas.annotations.Operation(
            summary = "Previews business references to the model being removed",
            description =
                    "Returns agent, matrix, and project reference counts for each business pool in read-only mode, along with available fallback text models retained in the pool; does not invoke models or modify configuration.")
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

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:list')")
    @GetMapping("/protocol-options")
    @io.swagger.v3.oas.annotations.Operation(summary = "Lists call protocols declared by Heart for a model type")
    public AjaxResult protocolOptions(@RequestParam(required = false) String modelType) {
        return success(modelDefinitions.protocolOptions(modelType));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:edit')")
    @PostMapping("/parameter-preview")
    @io.swagger.v3.oas.annotations.Operation(summary = "预览并校验模型能力参数")
    public AjaxResult previewParameters(@Valid @RequestBody ModelParameterPreviewRequest request) {
        return success(modelDefinitions.previewParameters(request.getDefinition(), request.getParameters()));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:add')")
    @Log(title = "AI底层模型配置与算力计费", businessType = BusinessType.INSERT, excludeParamNames = "dedicatedApiKey")
    @PostMapping
    public AjaxResult add(@RequestBody RightHandAiModel rightHandAiModel) {
        checkBusinessBindingPermission(rightHandAiModel);
        concurrencyConfigValidator.validateModelSave(rightHandAiModel);
        return toAjax(modelDefinitions.save(rightHandAiModel, true));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:edit')")
    @Log(title = "AI底层模型配置与算力计费", businessType = BusinessType.UPDATE, excludeParamNames = "dedicatedApiKey")
    @PutMapping
    public AjaxResult edit(@RequestBody RightHandAiModel rightHandAiModel) {
        checkBusinessBindingPermission(rightHandAiModel);
        if (rightHandAiModel.getConfigVersion() == null) {
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.mgt.platform.controller.right_hand_ai_model_controller.2"));
        }
        RightHandAiModel current = rightHandAiModelService.selectRightHandAiModelById(rightHandAiModel.getId());
        if (current == null) {
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.application_core.canvas.model.canvas_model_library_service.2"));
        }
        if (!java.util.Objects.equals(current.getConfigVersion(), rightHandAiModel.getConfigVersion())) {
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_ai_model_service_impl.2"));
        }
        if (modelDefinitions.isUnchanged(rightHandAiModel)) {
            return cn.tolim.righthand.support.result.AjaxResult.success(
                    Messages.get("message.mgt.platform.controller.right_hand_ai_model_controller.1"));
        }
        RightHandAiModel effective = new RightHandAiModel();
        cn.hutool.core.bean.BeanUtil.copyProperties(current, effective);
        cn.hutool.core.bean.BeanUtil.copyProperties(
                rightHandAiModel,
                effective,
                cn.hutool.core.bean.copier.CopyOptions.create().setIgnoreNullValue(true));
        effective.setBillingRuleJson(
                cn.tolim.righthand.application.core.platform.service.support.ModelConfigurationMerge.merge(
                        current.getBillingRuleJson(), rightHandAiModel.getBillingRuleJson()));
        if (rightHandAiModel.getModelCode() == null) rightHandAiModel.setModelCode(current.getModelCode());
        concurrencyConfigValidator.validateModelSave(effective);
        return toAjax(modelDefinitions.save(rightHandAiModel, false));
    }

    private void checkBusinessBindingPermission(RightHandAiModel model) {
        if (model.getBusinessBindings() != null && !SecurityUtils.hasPermi("right-hand:funcconfig:edit")) {
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.mgt.platform.controller.right_hand_ai_model_controller.3"));
        }
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:remove')")
    @Log(title = "AI底层模型配置与算力计费", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        return toAjax(orchestrationService.deleteModelsIfUnreferenced(ids, SecurityUtils.getUsername()));
    }
}
