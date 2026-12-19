package cn.tolim.righthand.application.core.skill.executor;

public interface SkillExecutor {
    String executorType();

    void execute(SkillExecutionContext context, SkillExecutionCallbacks callbacks);
}
