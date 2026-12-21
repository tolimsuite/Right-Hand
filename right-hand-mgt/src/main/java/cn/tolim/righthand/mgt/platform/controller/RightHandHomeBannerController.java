package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandHomeBanner;
import cn.tolim.righthand.application.core.platform.service.IRightHandHomeBannerService;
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
@RequestMapping(API_PATH + "/homebanner")
public class RightHandHomeBannerController extends BaseController {
    private static final String BANNER_TYPE_IMAGE = "image";
    private static final String BANNER_TYPE_VIDEO = "video";
    private static final String BANNER_TYPE_GIF = "gif";
    private static final String LINK_TYPE_EXTERNAL = "external";
    private static final String LINK_TYPE_INTERNAL = "internal";
    private static final String LINK_TYPE_NONE = "none";

    @Autowired
    private IRightHandHomeBannerService rightHandHomeBannerService;

    @PreAuthorize("@ss.hasPermi('right-hand:homebanner:list')")
    @GetMapping("/list")
    public TableDataInfo list(RightHandHomeBanner rightHandHomeBanner) {
        startPage();
        List<RightHandHomeBanner> list = rightHandHomeBannerService.selectRightHandHomeBannerList(rightHandHomeBanner);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:homebanner:export')")
    @Log(title = "首页Banner配置", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, RightHandHomeBanner rightHandHomeBanner) {
        List<RightHandHomeBanner> list = rightHandHomeBannerService.selectRightHandHomeBannerList(rightHandHomeBanner);
        ExcelUtil<RightHandHomeBanner> util = new ExcelUtil<RightHandHomeBanner>(RightHandHomeBanner.class);
        util.exportExcel(response, list, "首页Banner配置数据");
    }

    @PreAuthorize("@ss.hasPermi('right-hand:homebanner:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(rightHandHomeBannerService.selectRightHandHomeBannerById(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:homebanner:add')")
    @Log(title = "首页Banner配置", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody RightHandHomeBanner rightHandHomeBanner) {
        applyInsertDefaults(rightHandHomeBanner);
        validate(rightHandHomeBanner);
        return toAjax(rightHandHomeBannerService.insertRightHandHomeBanner(rightHandHomeBanner));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:homebanner:edit')")
    @Log(title = "首页Banner配置", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody RightHandHomeBanner rightHandHomeBanner) {
        if (Objects.isNull(rightHandHomeBanner) || Objects.isNull(rightHandHomeBanner.getId())) {
            log.error(Messages.get("log.mgt.platform.controller.right_hand_home_banner_controller.1"));
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.9"));
        }
        validate(rightHandHomeBanner);
        return toAjax(rightHandHomeBannerService.updateRightHandHomeBanner(rightHandHomeBanner));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:homebanner:remove')")
    @Log(title = "首页Banner配置", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        log.info(Messages.get(
                "log.mgt.platform.controller.right_hand_home_banner_controller.2",
                getUsername(),
                Arrays.toString(ids)));
        return toAjax(rightHandHomeBannerService.deleteRightHandHomeBannerByIds(ids));
    }

    private void applyInsertDefaults(RightHandHomeBanner rightHandHomeBanner) {
        if (Objects.isNull(rightHandHomeBanner)) {
            return;
        }
        if (StrUtil.isBlank(rightHandHomeBanner.getStatus())) {
            rightHandHomeBanner.setStatus("0");
        }
        if (Objects.isNull(rightHandHomeBanner.getSortOrder())) {
            rightHandHomeBanner.setSortOrder(0);
        }
        if (StrUtil.isBlank(rightHandHomeBanner.getLinkType())) {
            rightHandHomeBanner.setLinkType(LINK_TYPE_NONE);
        }
    }

    private void validate(RightHandHomeBanner rightHandHomeBanner) {
        if (Objects.isNull(rightHandHomeBanner)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.9"));
        }
        if (StrUtil.isBlank(rightHandHomeBanner.getTitle())) {
            throw new ServiceException(Messages.get("error.mgt.platform.controller.right_hand_faq_controller.1"));
        }
        String type = rightHandHomeBanner.getBannerType();
        if (StrUtil.isBlank(type)
                || (!BANNER_TYPE_IMAGE.equals(type)
                        && !BANNER_TYPE_VIDEO.equals(type)
                        && !BANNER_TYPE_GIF.equals(type))) {
            throw new ServiceException(
                    Messages.get("error.mgt.platform.controller.right_hand_home_banner_controller.1"));
        }
        if (StrUtil.isBlank(rightHandHomeBanner.getResourceUrl())) {
            throw new ServiceException(
                    Messages.get("error.mgt.platform.controller.right_hand_home_banner_controller.2"));
        }
        String linkType =
                StrUtil.isBlank(rightHandHomeBanner.getLinkType()) ? LINK_TYPE_NONE : rightHandHomeBanner.getLinkType();
        if (!LINK_TYPE_NONE.equals(linkType)
                && !LINK_TYPE_EXTERNAL.equals(linkType)
                && !LINK_TYPE_INTERNAL.equals(linkType)) {
            throw new ServiceException(
                    Messages.get("error.mgt.platform.controller.right_hand_home_banner_controller.3"));
        }
        if (LINK_TYPE_EXTERNAL.equals(linkType) || LINK_TYPE_INTERNAL.equals(linkType)) {
            String linkUrl = rightHandHomeBanner.getLinkUrl();
            if (StrUtil.isBlank(linkUrl)) {
                throw new ServiceException(
                        Messages.get("error.mgt.platform.controller.right_hand_home_banner_controller.4"));
            }
            String trimmed = linkUrl.trim();
            String lower = trimmed.toLowerCase();
            if (LINK_TYPE_EXTERNAL.equals(linkType)) {
                if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
                    throw new ServiceException(
                            Messages.get("error.mgt.platform.controller.right_hand_home_banner_controller.5"));
                }
            } else {
                if (!trimmed.startsWith("/") || trimmed.startsWith("//") || trimmed.startsWith("/\\")) {
                    throw new ServiceException(
                            Messages.get("error.mgt.platform.controller.right_hand_home_banner_controller.6"));
                }
            }
        }
        if (Objects.nonNull(rightHandHomeBanner.getStartTime())
                && Objects.nonNull(rightHandHomeBanner.getEndTime())
                && rightHandHomeBanner.getStartTime().after(rightHandHomeBanner.getEndTime())) {
            throw new ServiceException(
                    Messages.get("error.mgt.platform.controller.right_hand_home_banner_controller.7"));
        }
    }
}
