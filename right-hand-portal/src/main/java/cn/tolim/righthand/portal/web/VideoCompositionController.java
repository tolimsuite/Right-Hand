package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.plugin.video.VideoCompositionService;
import cn.tolim.righthand.request.dto.AssetView;
import cn.tolim.righthand.request.dto.VideoCompositionRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import cn.tolim.righthand.request.web.ApiRoutes;

@RestController
@RequestMapping(ApiRoutes.ASSET_VIDEO_COMPOSITIONS)
public class VideoCompositionController {

    private final VideoCompositionService videoCompositionService;

    public VideoCompositionController(VideoCompositionService videoCompositionService) {
        this.videoCompositionService = Validate.notNull(videoCompositionService, "videoCompositionService");
    }

    @PostMapping
    public ResponseEntity<AssetView> compose(@Valid @RequestBody VideoCompositionRequest request) {
        MediaAsset composed = videoCompositionService.compose(request.toOperation());
        URI location = URI.create(ApiRoutes.ASSETS + "/" + composed.assetId().value() + "/content");
        return ResponseEntity.created(location).body(AssetView.of(composed));
    }
}
