package cn.tolim.righthand.canvas.transfer;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.canvas.CanvasShare;
import cn.tolim.righthand.domain.canvas.CanvasShareField;
import cn.tolim.righthand.domain.canvas.ShareRepository;

import java.time.Clock;

public final class AssetContentAccessService {

    private final ShareRepository shareRepository;
    private final Clock clock;

    public AssetContentAccessService(ShareRepository shareRepository, Clock clock) {
        this.shareRepository = Validate.notNull(shareRepository, "shareRepository");
        this.clock = Validate.notNull(clock, "clock");
    }

    public void requireReadable(MediaAsset asset, String shareToken, boolean authenticated) {
        Validate.notNull(asset, "asset");
        if (authenticated) {
            return;
        }
        if (shareToken == null || shareToken.isBlank()) {
            throw new BizException(CommunalErrorCode.UNAUTHENTICATED);
        }
        CanvasShare share = shareRepository.findByToken(shareToken)
                .orElseThrow(() -> new BizException(CommunalErrorCode.UNAUTHENTICATED));
        if (share.expiredAt(clock.instant())) {
            throw new BizException(CommunalErrorCode.UNAUTHENTICATED);
        }
        if (!share.exposes(CanvasShareField.NODES) || !share.canvasId().equals(asset.canvasId())) {
            throw new BizException(CommunalErrorCode.FORBIDDEN);
        }
    }
}
