package cn.tolim.righthand.consumer.canvas.publication;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.canvas.publication.dto.CanvasPublicationRequests.*;
import cn.tolim.righthand.application.core.canvas.publication.service.CanvasPublicationService;
import cn.tolim.righthand.communal.annotation.Anonymous;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(API_PATH + "/public/canvas")
@RequiredArgsConstructor
public class CanvasPublicationPublicController {
    private final CanvasPublicationService service;

    @cn.tolim.righthand.communal.integration.crypto.annotation.CryptoIgnore
    @Anonymous
    @GetMapping("/media")
    public ResponseEntity<Resource> media(@RequestParam Long publicationId, @RequestParam Long resourceId) {
        return service.content(publicationId, resourceId, null, false);
    }

    @Anonymous
    @PostMapping("/channel")
    public AjaxResult channel() {
        return AjaxResult.success(service.channels());
    }

    @Anonymous
    @PostMapping("/list")
    public AjaxResult list(@Valid @RequestBody Page request) {
        return AjaxResult.success(service.list(request, true));
    }

    @Anonymous
    @PostMapping("/detail")
    public AjaxResult detail(@Valid @RequestBody Detail request) {
        return AjaxResult.success(service.detail(request.getPublicationId(), false));
    }
}
