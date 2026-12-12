package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.plugin.image.ImageDerivativeService;
import cn.tolim.righthand.request.dto.AssetView;
import cn.tolim.righthand.request.dto.ImageDerivativeOperationRequest;
import cn.tolim.righthand.request.dto.ImageDerivativeRequest;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import cn.tolim.righthand.request.web.ApiRoutes;

@RestController
@RequestMapping(ApiRoutes.ASSETS + "/{assetId}/image-derivatives")
public class ImageDerivativeController {

    private final ImageDerivativeService imageDerivativeService;

    public ImageDerivativeController(ImageDerivativeService imageDerivativeService) {
        this.imageDerivativeService = Validate.notNull(imageDerivativeService, "imageDerivativeService");
    }

    @Operation(summary = "生成图片衍生资源")
    @PostMapping
    public ResponseEntity<AssetView> derive(@PathVariable("assetId") String assetId,
                                            @Valid @RequestBody ImageDerivativeRequest request) {
        MediaAsset derived = imageDerivativeService.derive(Id.of(assetId),
                request.operations().stream().map(ImageDerivativeOperationRequest::toOperation).toList());
        URI location = URI.create(ApiRoutes.ASSETS + "/" + derived.assetId().value() + "/content");
        return ResponseEntity.created(location).body(AssetView.of(derived));
    }
}
