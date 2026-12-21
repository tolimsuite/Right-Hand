package cn.tolim.righthand.consumer.rps;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.common.vo.BatchOperationResultVO;
import cn.tolim.righthand.application.core.rps.dto.RpsCreateRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsDeleteRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsFormCreateRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsFormImageCreateRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsFormImageDeleteRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsFormImageListRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsFormImageUpdateRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsFormImageUpscaleRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsFormImageUseRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsFormListRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsQueryRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsSceneFormImageSplitRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsUpdateFormRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsUpdateMainRequest;
import cn.tolim.righthand.application.core.rps.service.IRpsBusinessService;
import cn.tolim.righthand.application.core.rps.service.IRpsFormImageBusinessService;
import cn.tolim.righthand.application.core.rps.vo.RpsAssetVO;
import cn.tolim.righthand.application.core.rps.vo.RpsFormImageDetailVO;
import cn.tolim.righthand.application.core.rps.vo.RpsFormVO;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Objects;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/user/asset/rps")
public class RpsController extends BaseController {
    private static final int MAX_FORM_USE_BATCH = 50;

    private static final int MAX_SCENE_SPLIT_BATCH = 10;

    private static final int MAX_ASSET_DELETE_BATCH = 50;

    @Resource
    private IRpsBusinessService rpsBusinessService;

    @Resource
    private IRpsFormImageBusinessService rpsFormImageBusinessService;

    @PostMapping("/create")
    public AjaxResult create(@Valid @RequestBody RpsCreateRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            RpsAssetVO vo = rpsBusinessService.createAsset(request, userId);
            return success(vo);
        } catch (ServiceException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.1", e.getMessage()));
            return error(e.getMessage());
        } catch (RuntimeException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.2"), e);
            return error(Messages.get("message.consumer.rps.asset_extract_controller.1"));
        }
    }

    @PostMapping("/form/create")
    public AjaxResult formCreate(@Valid @RequestBody RpsFormCreateRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            RpsAssetVO vo;
            if (java.util.Objects.equals("ai", request.getSourceType())) {
                vo = rpsBusinessService.createAiForm(request, userId);
            } else {
                vo = rpsBusinessService.createForm(request, userId);
            }
            return success(vo);
        } catch (ServiceException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.1", e.getMessage()));
            return error(e.getMessage());
        } catch (RuntimeException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.2"), e);
            return error(Messages.get("message.consumer.rps.asset_extract_controller.1"));
        }
    }

    @PostMapping("/list")
    public AjaxResult list(@Valid @RequestBody RpsQueryRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            List<RpsAssetVO> list = rpsBusinessService.queryAssetList(request, userId);
            return success(list);
        } catch (ServiceException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.1", e.getMessage()));
            return error(e.getMessage());
        } catch (RuntimeException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.2"), e);
            return error(Messages.get("message.consumer.rps.asset_extract_controller.1"));
        }
    }

    @PostMapping("/update-main")
    public AjaxResult updateMain(@Valid @RequestBody RpsUpdateMainRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            RpsAssetVO vo = rpsBusinessService.updateMainAsset(request, userId);
            return success(vo);
        } catch (ServiceException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.1", e.getMessage()));
            return error(e.getMessage());
        } catch (RuntimeException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.2"), e);
            return error(Messages.get("message.consumer.rps.asset_extract_controller.1"));
        }
    }

    @PostMapping("/update-form")
    public AjaxResult updateForm(@Valid @RequestBody RpsUpdateFormRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            RpsFormVO vo = rpsBusinessService.updateFormAsset(request, userId);
            return success(vo);
        } catch (ServiceException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.1", e.getMessage()));
            return error(e.getMessage());
        } catch (RuntimeException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.2"), e);
            return error(Messages.get("message.consumer.rps.asset_extract_controller.1"));
        }
    }

    @PostMapping("/delete")
    public AjaxResult delete(@Valid @RequestBody(required = false) RpsDeleteRequest request) {
        if (Objects.isNull(request) || !request.hasAnyId()) {
            return error(Messages.get("message.consumer.rps.rps_controller.1"));
        }
        if (Objects.nonNull(request.getFormId()) && request.isBatchMode()) {
            return error(Messages.get("message.consumer.rps.rps_controller.2"));
        }
        int rawCount = request.rawIdCount();
        if (rawCount > MAX_ASSET_DELETE_BATCH) {
            return error(Messages.get("message.consumer.rps.rps_controller.3"));
        }
        Long userId = SecurityUtils.getUserId();
        try {
            if (!request.isBatchMode()) {
                rpsBusinessService.deleteAsset(request, userId);
                return success(Messages.get("message.consumer.asset.controller.user_comic_asset_controller.3"));
            }
            List<Long> effective = request.effectiveIds();
            int dropped = rawCount - effective.size();
            BatchOperationResultVO result = rpsBusinessService.deleteAssetBatch(effective, userId);
            appendDroppedFailures(result, dropped);
            return success(result);
        } catch (ServiceException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.1", e.getMessage()));
            return error(e.getMessage());
        } catch (RuntimeException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.2"), e);
            return error(Messages.get("message.consumer.rps.asset_extract_controller.1"));
        }
    }

    @PostMapping("/form/use")
    public AjaxResult useForm(@Valid @RequestBody(required = false) RpsFormImageUseRequest request) {
        if (Objects.isNull(request) || !request.hasAnyId()) {
            return error(Messages.get("message.consumer.rps.rps_controller.1"));
        }
        int rawCount = request.rawIdCount();
        if (rawCount > MAX_FORM_USE_BATCH) {
            return error(Messages.get("message.consumer.rps.rps_controller.3"));
        }
        Long userId = SecurityUtils.getUserId();
        try {
            List<Long> effective = request.effectiveImageIds();
            int dropped = rawCount - effective.size();
            BatchOperationResultVO result = rpsBusinessService.useFormBatch(request.getProjectId(), effective, userId);
            appendDroppedFailures(result, dropped);
            return success(result);
        } catch (ServiceException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.1", e.getMessage()));
            return error(e.getMessage());
        } catch (RuntimeException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.2"), e);
            return error(Messages.get("message.consumer.rps.asset_extract_controller.1"));
        }
    }

    @PostMapping("/form/unuse")
    public AjaxResult unuseForm(@Valid @RequestBody(required = false) RpsFormImageUseRequest request) {
        if (Objects.isNull(request) || !request.hasAnyId()) {
            return error(Messages.get("message.consumer.rps.rps_controller.1"));
        }
        int rawCount = request.rawIdCount();
        if (rawCount > MAX_FORM_USE_BATCH) {
            return error(Messages.get("message.consumer.rps.rps_controller.3"));
        }
        Long userId = SecurityUtils.getUserId();
        try {
            List<Long> effective = request.effectiveImageIds();
            int dropped = rawCount - effective.size();
            BatchOperationResultVO result =
                    rpsBusinessService.unuseFormBatch(request.getProjectId(), effective, userId);
            appendDroppedFailures(result, dropped);
            return success(result);
        } catch (ServiceException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.1", e.getMessage()));
            return error(e.getMessage());
        } catch (RuntimeException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.2"), e);
            return error(Messages.get("message.consumer.rps.asset_extract_controller.1"));
        }
    }

    private void appendDroppedFailures(BatchOperationResultVO result, int dropped) {
        for (int i = 0; i < dropped; i++) {
            result.addFailure(null, Messages.get("error.application_core.common.error.rule.error_rule_service.1"));
        }
        result.summarize();
    }

    @PostMapping("/form-image/create")
    public AjaxResult formImageCreate(@Valid @RequestBody RpsFormImageCreateRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            return success(rpsFormImageBusinessService.createImage(request, userId));
        } catch (ServiceException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.1", e.getMessage()));
            return error(e.getMessage());
        } catch (RuntimeException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.2"), e);
            return error(Messages.get("message.consumer.rps.asset_extract_controller.1"));
        }
    }

    @PostMapping("/form-image/delete")
    public AjaxResult formImageDelete(@Valid @RequestBody RpsFormImageDeleteRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            rpsFormImageBusinessService.deleteImage(request.getImageId(), userId);
            return success(Messages.get("message.consumer.asset.controller.user_comic_asset_controller.3"));
        } catch (ServiceException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.1", e.getMessage()));
            return error(e.getMessage());
        } catch (RuntimeException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.2"), e);
            return error(Messages.get("message.consumer.rps.asset_extract_controller.1"));
        }
    }

    @PostMapping("/form/list")
    public AjaxResult formList(@RequestBody(required = false) RpsFormListRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            List<RpsFormVO> list = rpsBusinessService.queryFormList(request, userId);
            return success(list);
        } catch (ServiceException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.1", e.getMessage()));
            return error(e.getMessage());
        } catch (RuntimeException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.2"), e);
            return error(Messages.get("message.consumer.rps.asset_extract_controller.1"));
        }
    }

    @PostMapping("/form-image/update")
    public AjaxResult formImageUpdate(@Valid @RequestBody RpsFormImageUpdateRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            RpsFormImageDetailVO vo = rpsFormImageBusinessService.updateImage(request, userId);
            return success(vo);
        } catch (ServiceException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.1", e.getMessage()));
            return error(e.getMessage());
        } catch (RuntimeException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.2"), e);
            return error(Messages.get("message.consumer.rps.asset_extract_controller.1"));
        }
    }

    @PostMapping("/form-image/list")
    public AjaxResult formImageList(@RequestBody(required = false) RpsFormImageListRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            List<RpsFormImageDetailVO> list = rpsFormImageBusinessService.queryImageList(request, userId);
            return success(list);
        } catch (ServiceException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.1", e.getMessage()));
            return error(e.getMessage());
        } catch (RuntimeException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.2"), e);
            return error(Messages.get("message.consumer.rps.asset_extract_controller.1"));
        }
    }

    @PostMapping("/form-image/upscale")
    public AjaxResult formImageUpscale(@Valid @RequestBody RpsFormImageUpscaleRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            return success(rpsFormImageBusinessService.upscaleImage(request, userId));
        } catch (ServiceException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.1", e.getMessage()));
            return error(e.getMessage());
        } catch (RuntimeException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.2"), e);
            return error(Messages.get("message.consumer.rps.asset_extract_controller.1"));
        }
    }

    @PostMapping("/form-image/scene/split")
    public AjaxResult sceneSplit(@Valid @RequestBody(required = false) RpsSceneFormImageSplitRequest request) {
        if (Objects.isNull(request) || request.effectiveSourceIds().isEmpty()) {
            return error(Messages.get("message.consumer.rps.rps_controller.1"));
        }
        int rawCount = request.rawIdCount();
        if (rawCount > MAX_SCENE_SPLIT_BATCH) {
            return error(Messages.get("message.consumer.rps.rps_controller.3"));
        }
        Long userId = SecurityUtils.getUserId();
        try {
            List<Long> effective = request.effectiveSourceIds();
            int dropped = rawCount - effective.size();
            cn.tolim.righthand.application.core.rps.vo.RpsSceneFormImageBatchSplitVO vo =
                    rpsFormImageBusinessService.splitSceneImageBatch(request.getProjectId(), effective, userId);
            if (dropped > 0 && Objects.nonNull(vo.getSummary())) {
                for (int i = 0; i < dropped; i++) {
                    vo.getSummary()
                            .addFailure(
                                    null,
                                    Messages.get("error.application_core.common.error.rule.error_rule_service.1"));
                }
                vo.getSummary().summarize();
            }
            return success(vo);
        } catch (ServiceException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.1", e.getMessage()));
            return error(e.getMessage());
        } catch (RuntimeException e) {
            logger.error(Messages.get("log.consumer.rps.rps_controller.2"), e);
            return error(Messages.get("message.consumer.rps.asset_extract_controller.1"));
        }
    }
}
