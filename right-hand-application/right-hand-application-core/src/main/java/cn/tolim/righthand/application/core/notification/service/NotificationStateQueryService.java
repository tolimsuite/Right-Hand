package cn.tolim.righthand.application.core.notification.service;

import cn.tolim.righthand.application.core.notification.domain.RightHandNotificationSequence;
import cn.tolim.righthand.application.core.notification.domain.RightHandNotificationUserState;
import cn.tolim.righthand.application.core.notification.mapper.RightHandSystemNotificationMapper;
import cn.tolim.righthand.application.core.notification.vo.NotificationViews;
import cn.tolim.righthand.support.constant.HttpStatus;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.result.ApiErrorDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationStateQueryService {
    private final RightHandSystemNotificationMapper mapper;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public NotificationViews.State get(Long userId) {
        RightHandNotificationSequence sequence = mapper.selectSequence();
        if (sequence == null) {
            ApiErrorDetails detail = new ApiErrorDetails();
            detail.setErrorCode("NOTIFICATION_SEQUENCE_MISSING");
            detail.setReason("通知服务异常");
            detail.setRetryable(true);
            throw new ServiceException("通知服务异常", HttpStatus.ERROR).setClientErrorData(detail);
        }
        RightHandNotificationUserState userState = mapper.selectUserState(userId);
        long visibilityRevision = sequence.getVisibilityRevision() == null ? 0L : sequence.getVisibilityRevision();
        long readAllPublishSeq =
                userState == null || userState.getReadAllPublishSeq() == null ? 0L : userState.getReadAllPublishSeq();
        long readRevision = userState == null || userState.getReadRevision() == null ? 0L : userState.getReadRevision();
        NotificationViews.State state = new NotificationViews.State();
        state.setUnreadCount(mapper.countUnread(userId, readAllPublishSeq));
        state.setStateVersion(visibilityRevision + ":" + readRevision);
        return state;
    }
}
