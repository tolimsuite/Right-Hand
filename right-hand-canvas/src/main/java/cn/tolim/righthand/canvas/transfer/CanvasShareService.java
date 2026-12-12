package cn.tolim.righthand.canvas.transfer;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasDocumentRepository;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.CanvasShare;
import cn.tolim.righthand.domain.canvas.CanvasShareField;
import cn.tolim.righthand.domain.canvas.ShareRepository;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import cn.tolim.righthand.canvas.error.CanvasErrorCode;

public final class CanvasShareService {

    static final long MAX_EXPIRY_SECONDS = Duration.ofDays(30).toSeconds();

    private static final int TOKEN_BYTES = 32;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final CanvasRepository canvasRepository;
    private final ShareRepository shareRepository;
    private final CanvasDocumentRepository documentRepository;
    private final Clock clock;

    public CanvasShareService(CanvasRepository canvasRepository, ShareRepository shareRepository,
                              CanvasDocumentRepository documentRepository, Clock clock) {
        this.canvasRepository = Validate.notNull(canvasRepository, "canvasRepository");
        this.shareRepository = Validate.notNull(shareRepository, "shareRepository");
        this.documentRepository = Validate.notNull(documentRepository, "documentRepository");
        this.clock = Validate.notNull(clock, "clock");
    }

    public CanvasShare create(Id canvasId, Long expiresInSeconds, Set<CanvasShareField> fields) {
        requireCanvas(canvasId);
        Instant now = clock.instant();
        CanvasShare share = new CanvasShare(Id.generate(), canvasId, newToken(), now,
                expiry(now, expiresInSeconds), fields);
        shareRepository.save(share);
        return share;
    }

    public List<CanvasShare> list(Id canvasId) {
        requireCanvas(canvasId);
        return shareRepository.findByCanvas(canvasId);
    }

    public boolean revoke(Id shareId) {
        Validate.notNull(shareId, "shareId");
        return shareRepository.revoke(shareId);
    }

    public ResolvedShare resolve(String token) {
        Validate.notBlank(token, "token");
        CanvasShare share = shareRepository.findByToken(token)
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, "token"));
        if (share.expiredAt(clock.instant())) {
            throw new BizException(CanvasErrorCode.SHARE_EXPIRED, share.shareId().value());
        }
        Canvas canvas = requireCanvas(share.canvasId());
        CanvasDocument document = documentRepository.findByCanvasId(canvas.id())
                .orElseGet(CanvasDocument::empty);
        return new ResolvedShare(share, canvas, document);
    }

    private Canvas requireCanvas(Id canvasId) {
        return canvasRepository.findById(canvasId)
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, canvasId.value()));
    }

    private static Instant expiry(Instant now, Long expiresInSeconds) {
        if (expiresInSeconds == null || expiresInSeconds <= 0) {
            return null;
        }
        Validate.range(expiresInSeconds, "expiresInSeconds", 1, MAX_EXPIRY_SECONDS);
        return now.plusSeconds(expiresInSeconds);
    }

    private static String newToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public record ResolvedShare(CanvasShare share, Canvas canvas, CanvasDocument document) {

        public ResolvedShare {
            Validate.notNull(share, "share");
            Validate.notNull(canvas, "canvas");
            Validate.notNull(document, "document");
        }
    }
}
