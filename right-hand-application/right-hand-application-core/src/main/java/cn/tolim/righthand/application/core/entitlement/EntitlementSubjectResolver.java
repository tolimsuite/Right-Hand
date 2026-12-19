package cn.tolim.righthand.application.core.entitlement;

public interface EntitlementSubjectResolver {
    Subject resolve(Strategy strategy, Long actorUserId, Long projectOwnerUserId, Long teamId);

    enum Strategy {
        ACTOR,
        PROJECT_OWNER,
        TEAM
    }

    record Subject(String type, Long id) {}
}
