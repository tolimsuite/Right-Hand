package cn.tolim.righthand.mgt.canvas.publication;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.canvas.publication.dto.CanvasPublicationRequests.*;
import cn.tolim.righthand.application.core.canvas.publication.service.CanvasPublicationService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(API_PATH + "/audit/canvas")
@RequiredArgsConstructor
public class CanvasPublicationAdminController {
    private final CanvasPublicationService service;

    @PreAuthorize("@ss.hasPermi('right-hand:canvasAudit:query')")
    @GetMapping("/media")
    public ResponseEntity<Resource> media(@RequestParam Long publicationId, @RequestParam Long resourceId) {
        return service.content(publicationId, resourceId, null, true);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:canvasAudit:list')")
    @PostMapping("/list")
    public AjaxResult list(@Valid @RequestBody Page request) {
        return AjaxResult.success(service.list(request, false));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:canvasAudit:query')")
    @PostMapping("/detail")
    public AjaxResult detail(@Valid @RequestBody Detail request) {
        return AjaxResult.success(service.detail(request.getPublicationId(), true));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:canvasAudit:review')")
    @Log(title = "画布发布审核", businessType = BusinessType.UPDATE)
    @PostMapping("/review")
    public AjaxResult review(@Valid @RequestBody Review request) {
        if ("OFFLINE".equals(request.getAction()))
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.mgt.canvas.publication.canvas_publication_admin_controller.1"));
        return AjaxResult.success(service.review(request, "ADMIN:" + SecurityUtils.getUserId()));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:canvasAudit:offline')")
    @Log(title = "画布作品下架", businessType = BusinessType.UPDATE)
    @PostMapping("/offline")
    public AjaxResult offline(@Valid @RequestBody Review request) {
        request.setAction("OFFLINE");
        return AjaxResult.success(service.review(request, "ADMIN:" + SecurityUtils.getUserId()));
    }
}
