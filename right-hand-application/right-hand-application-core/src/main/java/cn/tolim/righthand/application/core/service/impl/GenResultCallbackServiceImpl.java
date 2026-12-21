package cn.tolim.righthand.application.core.service.impl;

import cn.tolim.righthand.application.core.domain.dto.GenResultCallbackDTO;
import cn.tolim.righthand.application.core.enums.GenResultTargetEnum;
import cn.tolim.righthand.application.core.enums.MediaTypeEnum;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicAsset;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicAssetService;
import cn.tolim.righthand.application.core.platform.service.IRightHandGenRecordService;
import cn.tolim.righthand.application.core.service.IGenResultCallbackService;
import cn.tolim.righthand.communal.core.domain.entity.SysUser;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.communal.utils.StringUtils;
import cn.tolim.righthand.core.service.ISysUserService;
import cn.tolim.righthand.support.i18n.Messages;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@RequiredArgsConstructor
@Service
public class GenResultCallbackServiceImpl implements IGenResultCallbackService {

    private final IRightHandComicAssetService rightHandComicAssetService;
    private final IRightHandGenRecordService rightHandGenRecordService;
    private final ISysUserService sysUserService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean handleGenResult(GenResultCallbackDTO dto) {
        validateRequired(dto);

        GenResultTargetEnum targetEnum = GenResultTargetEnum.getByValue(dto.getTarget());
        if (targetEnum == null) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.service.impl.gen_result_callback_service_impl.1"));
        }

        MediaTypeEnum mediaTypeEnum = MediaTypeEnum.getByValue(dto.getMediaType());
        if (mediaTypeEnum == null) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.service.impl.gen_result_callback_service_impl.2"));
        }

        return fillResultUrl(dto.getRecordId(), dto.getFileUrl(), dto.getTarget());
    }

    @Override
    public boolean fillResultUrl(Long recordId, String fileUrl, String category) {
        GenResultTargetEnum targetEnum = GenResultTargetEnum.getByValue(category);
        if (targetEnum == null) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.service.impl.gen_result_callback_service_impl.3"));
        }
        return switch (targetEnum) {
            case ASSET -> updateAssetUrl(recordId, fileUrl);
            case GEN_RECORD -> updateGenRecordUrl(recordId, fileUrl);
        };
    }

    private boolean updateAssetUrl(Long recordId, String fileUrl) {
        RightHandComicAsset asset = rightHandComicAssetService.selectRightHandComicAssetById(recordId);
        if (asset == null) {
            log.error(Messages.get("log.application_core.service.impl.gen_result_callback_service_impl.1", recordId));
            return false;
        }
        RightHandComicAsset update = new RightHandComicAsset();
        update.setId(recordId);
        update.setImageUrl(fileUrl);
        update.setUpdateTime(DateUtils.getNowDate());
        boolean result = rightHandComicAssetService.updateRightHandComicAsset(update) > 0;
        log.info(
                Messages.get("log.application_core.service.impl.gen_result_callback_service_impl.2", recordId, result));
        return result;
    }

    private boolean updateGenRecordUrl(Long recordId, String fileUrl) {
        RightHandGenRecord record = rightHandGenRecordService.selectRightHandGenRecordById(recordId);
        if (record == null) {
            log.error(Messages.get("log.application_core.service.impl.gen_result_callback_service_impl.3", recordId));
            return false;
        }
        record.setFileUrl(fileUrl);
        record.setStatus(1);
        record.setUpdateTime(DateUtils.getNowDate());
        boolean result = rightHandGenRecordService.updateById(record);
        log.info(
                Messages.get("log.application_core.service.impl.gen_result_callback_service_impl.4", recordId, result));
        return result;
    }

    private void validateRequired(GenResultCallbackDTO dto) {
        if (dto == null) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.service.impl.gen_result_callback_service_impl.4"));
        }
        if (dto.getRecordId() == null) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.service.impl.gen_result_callback_service_impl.5"));
        }
        if (dto.getUserId() == null) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.service.impl.gen_result_callback_service_impl.6"));
        }
        SysUser user = sysUserService.selectUserById(dto.getUserId());
        if (user == null) {
            log.error(Messages.get(
                    "log.application_core.service.impl.gen_result_callback_service_impl.5", dto.getUserId()));
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.service.impl.gen_result_callback_service_impl.7"));
        }
        if (StringUtils.isEmpty(dto.getTarget())) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.service.impl.gen_result_callback_service_impl.8"));
        }
        if (StringUtils.isEmpty(dto.getMediaType())) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.service.impl.gen_result_callback_service_impl.9"));
        }
        if (StringUtils.isEmpty(dto.getFileUrl())) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.service.impl.gen_result_callback_service_impl.10"));
        }
    }
}
