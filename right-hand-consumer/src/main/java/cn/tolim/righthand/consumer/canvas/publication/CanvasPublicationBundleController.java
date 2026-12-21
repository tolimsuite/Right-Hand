package cn.tolim.righthand.consumer.canvas.publication;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.canvas.publication.service.CanvasPublicationBundleService;
import cn.tolim.righthand.communal.integration.crypto.annotation.CryptoIgnore;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.result.AjaxResult;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping(API_PATH + "/user/canvas/publication/model")
@RequiredArgsConstructor
public class CanvasPublicationBundleController {
    private final CanvasPublicationBundleService service;

    @CryptoIgnore
    @org.springframework.security.access.prepost.PreAuthorize("@ss.hasPermi('right-hand:canvasModel:add')")
    @PostMapping("/upload")
    public AjaxResult upload(
            @RequestParam Long workspaceId,
            @RequestParam String operationId,
            @RequestParam String mediaType,
            @RequestParam String rootPath,
            @RequestParam("paths") List<String> paths,
            @RequestParam("files") List<MultipartFile> files)
            throws Exception {
        return AjaxResult.success(
                service.upload(workspaceId, SecurityUtils.getUserId(), operationId, mediaType, rootPath, paths, files));
    }

    @CryptoIgnore
    @PostMapping("/scene-asset")
    public AjaxResult sceneAsset(
            @RequestParam Long workspaceId, @RequestParam String operationId, @RequestParam("files") MultipartFile file)
            throws Exception {
        return AjaxResult.success(service.uploadSceneAsset(workspaceId, SecurityUtils.getUserId(), operationId, file));
    }
}
