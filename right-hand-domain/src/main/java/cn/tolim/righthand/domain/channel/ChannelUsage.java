package cn.tolim.righthand.domain.channel;

import cn.tolim.righthand.communal.money.TokenAmount;
import cn.tolim.righthand.communal.validation.Validate;

public record ChannelUsage(TokenAmount inputTokens, TokenAmount outputTokens) {

    public ChannelUsage {
        Validate.notNull(inputTokens, "inputTokens");
        Validate.notNull(outputTokens, "outputTokens");
    }

    public static ChannelUsage empty() {
        return new ChannelUsage(TokenAmount.zero(), TokenAmount.zero());
    }
}
