package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandNotice;
import cn.tolim.righthand.application.core.platform.service.IRightHandNoticeService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.poi.ExcelUtil;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.page.TableDataInfo;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Objects;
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
@RequestMapping(API_PATH + "/notice")
public class RightHandNoticeController extends BaseController {
    private static final String FLAG_NO = "0";
    private static final String FLAG_YES = "1";
    private static final String NOTICE_TYPE_SYSTEM = "system";
    private static final String NOTICE_TYPE_ACTIVITY = "activity";
    private static final String NOTICE_TYPE_UPDATE = "update";

    @Autowired
    private IRightHandNoticeService rightHandNoticeService;

    @PreAuthorize("@ss.hasPermi('right-hand:notice:list')")
    @GetMapping("/list")
    public TableDataInfo list(RightHandNotice rightHandNotice) {
        startPage();
        List<RightHandNotice> list = rightHandNoticeService.selectRightHandNoticeList(rightHandNotice);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:notice:export')")
    @Log(title = "C端公告", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, RightHandNotice rightHandNotice) {
        List<RightHandNotice> list = rightHandNoticeService.selectRightHandNoticeList(rightHandNotice);
        ExcelUtil<RightHandNotice> util = new ExcelUtil<RightHandNotice>(RightHandNotice.class);
        util.exportExcel(response, list, "C端公告数据");
    }

    @PreAuthorize("@ss.hasPermi('right-hand:notice:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(rightHandNoticeService.selectRightHandNoticeById(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:notice:add')")
    @Log(title = "C端公告", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody RightHandNotice rightHandNotice) {
        applyInsertDefaults(rightHandNotice);
        validate(rightHandNotice);
        return toAjax(rightHandNoticeService.insertRightHandNotice(rightHandNotice));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:notice:edit')")
    @Log(title = "C端公告", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody RightHandNotice rightHandNotice) {
        if (Objects.isNull(rightHandNotice) || Objects.isNull(rightHandNotice.getId())) {
            log.error(Messages.get("log.mgt.platform.controller.right_hand_notice_controller.1"));
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.9"));
        }
        validate(rightHandNotice);
        return toAjax(rightHandNoticeService.updateRightHandNotice(rightHandNotice));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:notice:remove')")
    @Log(title = "C端公告", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        log.info(Messages.get(
                "log.mgt.platform.controller.right_hand_notice_controller.2", getUsername(), Arrays.toString(ids)));
        return toAjax(rightHandNoticeService.deleteRightHandNoticeByIds(ids));
    }

    private void applyInsertDefaults(RightHandNotice rightHandNotice) {
        if (Objects.isNull(rightHandNotice)) {
            return;
        }
        if (StrUtil.isBlank(rightHandNotice.getStatus())) {
            rightHandNotice.setStatus("0");
        }
        if (Objects.isNull(rightHandNotice.getSortOrder())) {
            rightHandNotice.setSortOrder(0);
        }
        if (Objects.isNull(rightHandNotice.getViewCount())) {
            rightHandNotice.setViewCount(0L);
        }
        if (StrUtil.isBlank(rightHandNotice.getIsVideo())) {
            rightHandNotice.setIsVideo(FLAG_NO);
        }
        if (StrUtil.isBlank(rightHandNotice.getIsTop())) {
            rightHandNotice.setIsTop(FLAG_NO);
        }
        if (StrUtil.isBlank(rightHandNotice.getNoticeType())) {
            rightHandNotice.setNoticeType(NOTICE_TYPE_SYSTEM);
        }
        if (Objects.isNull(rightHandNotice.getPublishTime())) {
            rightHandNotice.setPublishTime(new Date());
        }
    }

    private void validate(RightHandNotice rightHandNotice) {
        if (Objects.isNull(rightHandNotice)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.9"));
        }
        if (StrUtil.isBlank(rightHandNotice.getTitle())) {
            throw new ServiceException(Messages.get("error.mgt.platform.controller.right_hand_faq_controller.1"));
        }
        if (StrUtil.isBlank(rightHandNotice.getContent())) {
            throw new ServiceException(
                    Messages.get("error.application_core.script.service.impl.user_script_business_service_impl.7"));
        }
        String noticeType = rightHandNotice.getNoticeType();
        if (StrUtil.isNotBlank(noticeType)
                && !NOTICE_TYPE_SYSTEM.equals(noticeType)
                && !NOTICE_TYPE_ACTIVITY.equals(noticeType)
                && !NOTICE_TYPE_UPDATE.equals(noticeType)) {
            log.error(Messages.get("log.mgt.platform.controller.right_hand_notice_controller.3", noticeType));
            throw new ServiceException(Messages.get("error.mgt.platform.controller.right_hand_notice_controller.1"));
        }
        String isVideo = rightHandNotice.getIsVideo();
        if (StrUtil.isNotBlank(isVideo) && !FLAG_NO.equals(isVideo) && !FLAG_YES.equals(isVideo)) {
            log.error(Messages.get("log.mgt.platform.controller.right_hand_notice_controller.4", isVideo));
            throw new ServiceException(Messages.get("error.mgt.platform.controller.right_hand_notice_controller.2"));
        }
        String isTop = rightHandNotice.getIsTop();
        if (StrUtil.isNotBlank(isTop) && !FLAG_NO.equals(isTop) && !FLAG_YES.equals(isTop)) {
            log.error(Messages.get("log.mgt.platform.controller.right_hand_notice_controller.5", isTop));
            throw new ServiceException(Messages.get("error.mgt.platform.controller.right_hand_notice_controller.3"));
        }
        if (FLAG_YES.equals(isVideo) && StrUtil.isBlank(rightHandNotice.getVideoUrl())) {
            throw new ServiceException(Messages.get("error.mgt.platform.controller.right_hand_notice_controller.4"));
        }
        if (Objects.nonNull(rightHandNotice.getStartTime())
                && Objects.nonNull(rightHandNotice.getEndTime())
                && rightHandNotice.getStartTime().after(rightHandNotice.getEndTime())) {
            throw new ServiceException(
                    Messages.get("error.mgt.platform.controller.right_hand_home_banner_controller.7"));
        }
    }
}
