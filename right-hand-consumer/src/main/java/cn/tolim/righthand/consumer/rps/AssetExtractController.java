package cn.tolim.righthand.consumer.rps;

import cn.tolim.righthand.application.core.notify.service.IWechatNotifyService;
import cn.tolim.righthand.application.core.rps.dto.AssetExtractRequest;
import cn.tolim.righthand.application.core.rps.dto.AssetExtractTaskVO;
import cn.tolim.righthand.application.core.rps.dto.ExtractCostEstimateRequest;
import cn.tolim.righthand.application.core.rps.dto.FormCardImageGenerateRequest;
import cn.tolim.righthand.application.core.rps.dto.FormEditChatImageGenerateRequest;
import cn.tolim.righthand.application.core.rps.dto.FormGenerateRequest;
import cn.tolim.righthand.application.core.rps.dto.FormImageGenerateRequest;
import cn.tolim.righthand.application.core.rps.dto.FormMultiViewImageGenerateRequest;
import cn.tolim.righthand.application.core.rps.service.IAssetExtractService;
import cn.tolim.righthand.application.core.rps.service.IFormEditChatImageService;
import cn.tolim.righthand.application.core.rps.service.IFormMultiViewImageService;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/user/asset/extract")
public class AssetExtractController extends BaseController {
    @Resource
    private IAssetExtractService assetExtractService;

    @Resource
    private IFormMultiViewImageService formMultiViewImageService;

    @Resource
    private IFormEditChatImageService formEditChatImageService;

    @Resource
    private IWechatNotifyService wechatNotifyService;

    @PostMapping("/estimate")
    public AjaxResult estimate(@Valid @RequestBody ExtractCostEstimateRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            AssetExtractRequest extractRequest = new AssetExtractRequest();
            extractRequest.setProjectId(request.getProjectId());
            extractRequest.setEpisodeId(request.getEpisodeId());
            extractRequest.setExtractTypes(request.getExtractTypes());
            extractRequest.setExtractScope(request.getExtractScope());
            return success(assetExtractService.estimateCost(extractRequest, userId));
        } catch (ServiceException e) {
            logger.error("资产提取业务拒绝: {}", e.getMessage());
            return error(e.getMessage());
        } catch (RuntimeException e) {
            logger.error("资产提取接口处理异常", e);
            return error("操作失败");
        }
    }

    @PostMapping("/parallel")
    public AjaxResult parallelExtract(@Valid @RequestBody AssetExtractRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            AssetExtractTaskVO vo = assetExtractService.extractAssets(request, userId);
            wechatNotifyService.notifyTaskStarted(vo.getTaskId());
            return success(vo);
        } catch (ServiceException e) {
            logger.error("资产提取业务拒绝: {}", e.getMessage());
            return error(e.getMessage());
        } catch (RuntimeException e) {
            logger.error("资产提取接口处理异常", e);
            return error("操作失败");
        }
    }

    @PostMapping("/form/generate")
    public AjaxResult generateForm(@Valid @RequestBody FormGenerateRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            AssetExtractTaskVO vo = assetExtractService.batchGenerateForm(
                    request.getAssetIds(), userId, request.getAgentCode(), request.getModelCode());
            wechatNotifyService.notifyTaskStarted(vo.getTaskId());
            return success(vo);
        } catch (ServiceException e) {
            logger.error("资产提取业务拒绝: {}", e.getMessage());
            return error(e.getMessage());
        } catch (RuntimeException e) {
            logger.error("资产提取接口处理异常", e);
            return error("操作失败");
        }
    }

    @PostMapping("/form/generate-image")
    public AjaxResult generateFormImage(@Valid @RequestBody FormImageGenerateRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            AssetExtractTaskVO vo = assetExtractService.batchGenerateFormImage(
                    request.getFormIds(), userId,
                    request.getAgentCode(), request.getModelCode(),
                    request.getResolution(), request.getAspectRatio());
            wechatNotifyService.notifyTaskStarted(vo.getTaskId());
            return success(vo);
        } catch (ServiceException e) {
            logger.error("资产提取业务拒绝: {}", e.getMessage());
            return error(e.getMessage());
        } catch (RuntimeException e) {
            logger.error("资产提取接口处理异常", e);
            return error("操作失败");
        }
    }

    @PostMapping("/form/generate-card-image")
    public AjaxResult generateCardImage(@Valid @RequestBody FormCardImageGenerateRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            AssetExtractTaskVO vo = assetExtractService.batchGenerateCardImage(
                    request.getImageIds(), userId,
                    request.getAgentCode(), request.getModelCode(),
                    request.getResolution(), request.getAspectRatio());
            wechatNotifyService.notifyTaskStarted(vo.getTaskId());
            return success(vo);
        } catch (ServiceException e) {
            logger.error("资产提取业务拒绝: {}", e.getMessage());
            return error(e.getMessage());
        } catch (RuntimeException e) {
            logger.error("资产提取接口处理异常", e);
            return error("操作失败");
        }
    }

    @PostMapping("/form/generate-multi-view-image")
    public AjaxResult generateMultiViewImage(@Valid @RequestBody FormMultiViewImageGenerateRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            return success(formMultiViewImageService.generateMultiViewImage(request, userId));
        } catch (ServiceException e) {
            logger.error("资产提取业务拒绝: {}", e.getMessage());
            return error(e.getMessage());
        } catch (RuntimeException e) {
            logger.error("资产提取接口处理异常", e);
            return error("操作失败");
        }
    }

    @PostMapping("/form/generate-creation-image")
    public AjaxResult generateEditChatImage(@Valid @RequestBody FormEditChatImageGenerateRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            return success(formEditChatImageService.generateEditChatImage(request, userId));
        } catch (ServiceException e) {
            logger.error("资产提取业务拒绝: {}", e.getMessage());
            return error(e.getMessage());
        } catch (RuntimeException e) {
            logger.error("资产提取接口处理异常", e);
            return error("操作失败");
        }
    }
}
