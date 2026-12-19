package cn.tolim.righthand.communal.moderation;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.moderation.properties.ImageModerationProperties;
import java.util.Objects;

public final class ModerationDecider {
    private static final String SUGGESTION_BLOCK = "Block";

    private static final String SUGGESTION_REVIEW = "Review";

    private ModerationDecider() {}

    public static ModerationDecision decide(ModerationResult result, ImageModerationProperties props) {
        if (Objects.isNull(result) || result.isError()) {
            return ModerationDecision.ERROR;
        }

        String suggestion = result.getSuggestion();
        if (StrUtil.equalsIgnoreCase(suggestion, SUGGESTION_BLOCK)) {
            return ModerationDecision.BLOCK;
        }

        if (StrUtil.equalsIgnoreCase(suggestion, SUGGESTION_REVIEW)) {
            boolean blockReview = Objects.nonNull(props) && props.isBlockOnSuggestionReview();
            return blockReview ? ModerationDecision.BLOCK : ModerationDecision.REVIEW;
        }

        return ModerationDecision.PASS;
    }
}
