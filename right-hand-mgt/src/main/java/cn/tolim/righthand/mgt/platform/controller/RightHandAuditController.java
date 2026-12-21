package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.audit.dto.AdminAuditActionRequest;
import cn.tolim.righthand.application.core.audit.dto.AdminAuditDetailRequest;
import cn.tolim.righthand.application.core.audit.dto.AdminAuditRecordQueryRequest;
import cn.tolim.righthand.application.core.audit.dto.AdminEpisodeAuditQueryRequest;
import cn.tolim.righthand.application.core.audit.dto.AdminProjectAuditQueryRequest;
import cn.tolim.righthand.application.core.audit.service.IAdminAuditBusinessService;
import cn.tolim.righthand.application.core.audit.vo.AuditEpisodeDetailVO;
import cn.tolim.righthand.application.core.audit.vo.AuditEpisodeListVO;
import cn.tolim.righthand.application.core.audit.vo.AuditMovieDetailVO;
import cn.tolim.righthand.application.core.audit.vo.AuditProjectDetailVO;
import cn.tolim.righthand.application.core.audit.vo.AuditRecordVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import com.github.pagehelper.PageInfo;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/audit")
public class RightHandAuditController extends BaseController {
    @Resource
    private IAdminAuditBusinessService adminAuditBusinessService;

    @PreAuthorize("@ss.hasPermi('right-hand:audit:list')")
    @PostMapping("/project/list")
    public AjaxResult projectList(@RequestBody AdminProjectAuditQueryRequest request) {
        startPage();
        List<RightHandComicProject> list = adminAuditBusinessService.selectAuditProjectList(request);
        return buildPageResult(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:audit:list')")
    @PostMapping("/movie/list")
    public AjaxResult movieList(@RequestBody AdminProjectAuditQueryRequest request) {
        startPage();
        List<RightHandComicProject> list = adminAuditBusinessService.selectAuditMovieList(request);
        return buildPageResult(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:audit:list')")
    @PostMapping("/episode/list")
    public AjaxResult episodeList(@RequestBody AdminEpisodeAuditQueryRequest request) {
        startPage();
        List<AuditEpisodeListVO> list = adminAuditBusinessService.selectAuditEpisodeList(request);
        return buildPageResult(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:audit:audit')")
    @Log(title = "项目审核", businessType = BusinessType.UPDATE)
    @PostMapping("/project/audit")
    public AjaxResult auditProject(@Valid @RequestBody AdminAuditActionRequest request) {
        adminAuditBusinessService.auditProject(request, SecurityUtils.getUsername());
        return AjaxResult.success(Messages.get("message.mgt.platform.controller.right_hand_audit_controller.1"));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:audit:audit')")
    @Log(title = "剧集审核", businessType = BusinessType.UPDATE)
    @PostMapping("/episode/audit")
    public AjaxResult auditEpisode(@Valid @RequestBody AdminAuditActionRequest request) {
        adminAuditBusinessService.auditEpisode(request, SecurityUtils.getUsername());
        return AjaxResult.success(Messages.get("message.mgt.platform.controller.right_hand_audit_controller.1"));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:audit:query')")
    @PostMapping("/project/detail")
    public AjaxResult projectDetail(@Valid @RequestBody AdminAuditDetailRequest request) {
        AuditProjectDetailVO detail = adminAuditBusinessService.getProjectAuditDetail(request);
        return AjaxResult.success(detail);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:audit:query')")
    @PostMapping("/movie/detail")
    public AjaxResult movieDetail(@Valid @RequestBody AdminAuditDetailRequest request) {
        AuditMovieDetailVO detail = adminAuditBusinessService.getMovieAuditDetail(request);
        return AjaxResult.success(detail);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:audit:query')")
    @PostMapping("/episode/detail")
    public AjaxResult episodeDetail(@Valid @RequestBody AdminAuditDetailRequest request) {
        AuditEpisodeDetailVO detail = adminAuditBusinessService.getEpisodeAuditDetail(request);
        return AjaxResult.success(detail);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:audit:list')")
    @PostMapping("/record/list")
    public AjaxResult recordList(@RequestBody AdminAuditRecordQueryRequest request) {
        startPage();
        List<AuditRecordVO> list = adminAuditBusinessService.selectAuditRecordList(request);
        return buildPageResult(list);
    }

    private AjaxResult buildPageResult(List<?> list) {
        AjaxResult result = AjaxResult.success();
        result.put("total", new PageInfo(list).getTotal());
        result.put("data", list);
        return result;
    }
}
