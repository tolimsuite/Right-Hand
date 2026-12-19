package cn.tolim.righthand.application.core.rps.exception;

import cn.tolim.righthand.application.core.rps.vo.RpsAssetVO;
import java.util.List;
import lombok.Getter;

@Getter
public class PartialExtractionException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    private final List<RpsAssetVO> partialAssets;

    public PartialExtractionException(String message, List<RpsAssetVO> partialAssets) {
        super(message);
        this.partialAssets = partialAssets;
    }
}
