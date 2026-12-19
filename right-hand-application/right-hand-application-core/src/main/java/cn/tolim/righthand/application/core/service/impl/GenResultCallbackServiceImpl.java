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
            throw new IllegalArgumentException("非法的 target 值: " + dto.getTarget() + "，合法值: asset / gen_record");
        }

        MediaTypeEnum mediaTypeEnum = MediaTypeEnum.getByValue(dto.getMediaType());
        if (mediaTypeEnum == null) {
            throw new IllegalArgumentException("非法的 mediaType 值: " + dto.getMediaType() + "，合法值: image / video");
        }

        return fillResultUrl(dto.getRecordId(), dto.getFileUrl(), dto.getTarget());
    }

    @Override
    public boolean fillResultUrl(Long recordId, String fileUrl, String category) {
        GenResultTargetEnum targetEnum = GenResultTargetEnum.getByValue(category);
        if (targetEnum == null) {
            throw new IllegalArgumentException("非法的 category 值: " + category + "，合法值: asset / gen_record");
        }
        return switch (targetEnum) {
            case ASSET -> updateAssetUrl(recordId, fileUrl);
            case GEN_RECORD -> updateGenRecordUrl(recordId, fileUrl);
        };
    }

    private boolean updateAssetUrl(Long recordId, String fileUrl) {
        RightHandComicAsset asset = rightHandComicAssetService.selectRightHandComicAssetById(recordId);
        if (asset == null) {
            log.error("资产记录不存在, recordId={}", recordId);
            return false;
        }
        RightHandComicAsset update = new RightHandComicAsset();
        update.setId(recordId);
        update.setImageUrl(fileUrl);
        update.setUpdateTime(DateUtils.getNowDate());
        boolean result = rightHandComicAssetService.updateRightHandComicAsset(update) > 0;
        log.info("资产回填完成, recordId={}, 更新结果={}", recordId, result);
        return result;
    }

    private boolean updateGenRecordUrl(Long recordId, String fileUrl) {
        RightHandGenRecord record = rightHandGenRecordService.selectRightHandGenRecordById(recordId);
        if (record == null) {
            log.error("生成记录不存在, recordId={}", recordId);
            return false;
        }
        record.setFileUrl(fileUrl);
        record.setStatus(1);
        record.setUpdateTime(DateUtils.getNowDate());
        boolean result = rightHandGenRecordService.updateById(record);
        log.info("生成记录回填完成, recordId={}, 更新结果={}", recordId, result);
        return result;
    }

    private void validateRequired(GenResultCallbackDTO dto) {
        if (dto == null) {
            throw new IllegalArgumentException("回调参数不能为空");
        }
        if (dto.getRecordId() == null) {
            throw new IllegalArgumentException("recordId 不能为空");
        }
        if (dto.getUserId() == null) {
            throw new IllegalArgumentException("userId 不能为空");
        }
        SysUser user = sysUserService.selectUserById(dto.getUserId());
        if (user == null) {
            log.error("用户不存在, userId={}", dto.getUserId());
            throw new IllegalArgumentException("用户不存在, userId=" + dto.getUserId());
        }
        if (StringUtils.isEmpty(dto.getTarget())) {
            throw new IllegalArgumentException("target 不能为空");
        }
        if (StringUtils.isEmpty(dto.getMediaType())) {
            throw new IllegalArgumentException("mediaType 不能为空");
        }
        if (StringUtils.isEmpty(dto.getFileUrl())) {
            throw new IllegalArgumentException("fileUrl 不能为空");
        }
    }
}
