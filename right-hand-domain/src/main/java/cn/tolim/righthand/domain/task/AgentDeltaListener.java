package cn.tolim.righthand.domain.task;

@FunctionalInterface
public interface AgentDeltaListener {

    void onDelta(AgentDeltaChannel channel, String delta);
}
