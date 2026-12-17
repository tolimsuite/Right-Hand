package com.righthand.model.service.tokenhub;

import java.util.List;

public record TokenHubModelPage(List<TokenHubModelView> items, long total) {
    public TokenHubModelPage {
        items = List.copyOf(items);
    }
}
