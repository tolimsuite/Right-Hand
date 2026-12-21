package cn.tolim.righthand.application.core.entitlement.impl;

import cn.tolim.righthand.application.core.entitlement.EntitlementSubjectResolver;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import org.springframework.stereotype.Service;

@Service
public class DefaultEntitlementSubjectResolver implements EntitlementSubjectResolver {
    @Override
    public Subject resolve(Strategy strategy, Long actorUserId, Long projectOwnerUserId, Long teamId) {
        return switch (strategy) {
            case ACTOR -> userSubject(actorUserId, "操作用户权益主体不存在");
            case PROJECT_OWNER -> userSubject(projectOwnerUserId, "项目所有者权益主体不存在");
            case TEAM ->
                throw new ServiceException(
                        Messages.get("error.application_core.entitlement.impl.default_entitlement_subject_resolver.1"));
        };
    }

    private Subject userSubject(Long id, String missingSubjectMessage) {
        if (id == null) {
            throw new ServiceException(missingSubjectMessage);
        }
        return new Subject("USER", id);
    }
}
