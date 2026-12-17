package com.righthand.model.service.tokenhub;

import java.util.List;

public record TokenHubEndpointPage(List<TokenHubEndpointView> items, long total) {
    public TokenHubEndpointPage {
        items = List.copyOf(items);
    }
}
