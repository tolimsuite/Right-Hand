package cn.tolim.righthand.application.core.runtime.assistant.admission;

public interface RuntimeOperationSubmissionGuard {
    RuntimeOperationSubmissionDecision claim(RuntimeOperationSubmissionClaim claim);

    default RuntimeOperationSubmissionDecision assertBeforeTaskBinding(RuntimeOperationSubmissionClaim claim) {
        throw new cn.tolim.righthand.support.exception.ServiceException("OPERATION_TASK_BINDING_GUARD_UNAVAILABLE");
    }

    default void attachSkillRun(RuntimeOperationSubmissionClaim claim, Long childRunId) {
        throw new cn.tolim.righthand.support.exception.ServiceException("OPERATION_SKILL_BINDING_GUARD_UNAVAILABLE");
    }
}
