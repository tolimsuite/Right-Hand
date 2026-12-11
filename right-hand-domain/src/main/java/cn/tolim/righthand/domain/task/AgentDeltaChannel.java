package cn.tolim.righthand.domain.task;

import java.util.Optional;

public enum AgentDeltaChannel {

    PLAN("plan"),
    TEXT("text");

    private final String wireValue;

    AgentDeltaChannel(String wireValue) {
        this.wireValue = wireValue;
    }

    public String wireValue() {
        return wireValue;
    }

    public static Optional<AgentDeltaChannel> fromWire(String wireValue) {
        for (AgentDeltaChannel channel : values()) {
            if (channel.wireValue.equals(wireValue)) {
                return Optional.of(channel);
            }
        }
        return Optional.empty();
    }

    public static boolean isWireValue(String wireValue) {
        return fromWire(wireValue).isPresent();
    }
}
