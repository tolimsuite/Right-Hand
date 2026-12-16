package com.righthand.model.service;

import java.util.List;

public record TokenHubModelPage(List<TokenHubModelView> items, long total) {
    public TokenHubModelPage {
        items = List.copyOf(items);
    }
}
