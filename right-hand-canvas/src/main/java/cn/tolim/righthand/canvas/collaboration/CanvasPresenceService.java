package cn.tolim.righthand.canvas.collaboration;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.CanvasParticipant;
import cn.tolim.righthand.domain.canvas.CanvasParticipantUpdate;
import cn.tolim.righthand.domain.canvas.CanvasPresenceRepository;
import cn.tolim.righthand.domain.canvas.CanvasRepository;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import cn.tolim.righthand.canvas.error.CanvasErrorCode;

public final class CanvasPresenceService {

    private final CanvasRepository canvasRepository;
    private final CanvasPresenceRepository presenceRepository;
    private final Clock clock;
    private final Duration participantTtl;

    public CanvasPresenceService(CanvasRepository canvasRepository, CanvasPresenceRepository presenceRepository,
                                 Clock clock, Duration participantTtl) {
        this.canvasRepository = Validate.notNull(canvasRepository, "canvasRepository");
        this.presenceRepository = Validate.notNull(presenceRepository, "presenceRepository");
        this.clock = Validate.notNull(clock, "clock");
        this.participantTtl = Validate.notNull(participantTtl, "participantTtl");
        Validate.isTrue(!participantTtl.isNegative() && !participantTtl.isZero(),
                CommunalErrorCode.INVALID_ARGUMENT, "participantTtl");
    }

    public CanvasParticipant heartbeat(Id canvasId, CanvasParticipantUpdate update) {
        requireCanvas(canvasId);
        Validate.notNull(update, "update");
        Instant now = clock.instant();
        CanvasParticipant participant = new CanvasParticipant(update, now);
        presenceRepository.touch(canvasId, participant, now.plus(participantTtl));
        return participant;
    }

    public List<CanvasParticipant> active(Id canvasId) {
        requireCanvas(canvasId);
        return presenceRepository.active(canvasId, clock.instant());
    }

    private void requireCanvas(Id canvasId) {
        Validate.notNull(canvasId, "canvasId");
        if (!canvasRepository.exists(canvasId)) {
            throw new BizException(CanvasErrorCode.CANVAS_NOT_FOUND, canvasId.value());
        }
    }
}
