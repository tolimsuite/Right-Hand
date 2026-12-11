package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.asset.ObjectStorage;
import cn.tolim.righthand.request.api.AssetListView;
import cn.tolim.righthand.request.api.AssetView;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping(ApiRoutes.ASSETS)
public class AssetController {

    private final AssetRepository assetRepository;
    private final ObjectStorage objectStorage;

    public AssetController(AssetRepository assetRepository, ObjectStorage objectStorage) {
        this.assetRepository = assetRepository;
        this.objectStorage = objectStorage;
    }

    @GetMapping("/tasks/{taskId}")
    public AssetListView byTask(@PathVariable("taskId") String taskId) {
        return toView(assetRepository.findByTask(Id.of(taskId)));
    }

    @GetMapping("/canvases/{canvasId}")
    public AssetListView byCanvas(@PathVariable("canvasId") String canvasId) {
        return toView(assetRepository.findByCanvas(Id.of(canvasId)));
    }

    @GetMapping("/{assetId}/content")
    public ResponseEntity<byte[]> content(@PathVariable("assetId") String assetId) {
        MediaAsset asset = assetRepository.findById(Id.of(assetId))
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, assetId));
        byte[] content = objectStorage.get(asset.uri())
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, assetId));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(asset.mediaType()))
                .body(content);
    }

    private static AssetListView toView(List<MediaAsset> assets) {
        return new AssetListView(assets.stream().map(AssetView::of).toList());
    }
}
