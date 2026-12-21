package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandFaq;
import cn.tolim.righthand.application.core.platform.service.IRightHandFaqService;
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
@RequestMapping(API_PATH + "/faq")
public class RightHandFaqController extends BaseController {
    @Autowired
    private IRightHandFaqService rightHandFaqService;

    @PreAuthorize("@ss.hasPermi('right-hand:faq:list')")
    @GetMapping("/list")
    public TableDataInfo list(RightHandFaq rightHandFaq) {
        startPage();
        List<RightHandFaq> list = rightHandFaqService.selectRightHandFaqList(rightHandFaq);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:faq:export')")
    @Log(title = "常见问题", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, RightHandFaq rightHandFaq) {
        List<RightHandFaq> list = rightHandFaqService.selectRightHandFaqList(rightHandFaq);
        ExcelUtil<RightHandFaq> util = new ExcelUtil<RightHandFaq>(RightHandFaq.class);
        util.exportExcel(response, list, "常见问题数据");
    }

    @PreAuthorize("@ss.hasPermi('right-hand:faq:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(rightHandFaqService.selectRightHandFaqById(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:faq:add')")
    @Log(title = "常见问题", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody RightHandFaq rightHandFaq) {
        applyInsertDefaults(rightHandFaq);
        validate(rightHandFaq);
        return toAjax(rightHandFaqService.insertRightHandFaq(rightHandFaq));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:faq:edit')")
    @Log(title = "常见问题", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody RightHandFaq rightHandFaq) {
        if (Objects.isNull(rightHandFaq) || Objects.isNull(rightHandFaq.getId())) {
            log.error(Messages.get("log.mgt.platform.controller.right_hand_faq_controller.1"));
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.9"));
        }
        validate(rightHandFaq);
        return toAjax(rightHandFaqService.updateRightHandFaq(rightHandFaq));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:faq:remove')")
    @Log(title = "常见问题", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        log.info(Messages.get(
                "log.mgt.platform.controller.right_hand_faq_controller.2", getUsername(), Arrays.toString(ids)));
        return toAjax(rightHandFaqService.deleteRightHandFaqByIds(ids));
    }

    private void applyInsertDefaults(RightHandFaq rightHandFaq) {
        if (Objects.isNull(rightHandFaq)) {
            return;
        }
        if (StrUtil.isBlank(rightHandFaq.getStatus())) {
            rightHandFaq.setStatus("0");
        }
        if (Objects.isNull(rightHandFaq.getSortOrder())) {
            rightHandFaq.setSortOrder(0);
        }
        if (Objects.isNull(rightHandFaq.getViewCount())) {
            rightHandFaq.setViewCount(0L);
        }
        if (Objects.isNull(rightHandFaq.getPublishTime())) {
            rightHandFaq.setPublishTime(new Date());
        }
    }

    private void validate(RightHandFaq rightHandFaq) {
        if (Objects.isNull(rightHandFaq)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.9"));
        }
        if (StrUtil.isBlank(rightHandFaq.getTitle())) {
            throw new ServiceException(Messages.get("error.mgt.platform.controller.right_hand_faq_controller.1"));
        }
        if (StrUtil.isBlank(rightHandFaq.getContent())) {
            throw new ServiceException(
                    Messages.get("error.application_core.script.service.impl.user_script_business_service_impl.7"));
        }
    }
}
