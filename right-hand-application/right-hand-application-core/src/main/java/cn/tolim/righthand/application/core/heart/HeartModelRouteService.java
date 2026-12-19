package cn.tolim.righthand.application.core.heart;

import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class HeartModelRouteService {
    private final HeartGatewayHttpClient httpClient;

    public HeartRouteCatalog listRoutes(String routeKey, String status) {
        HeartRouteCatalog catalog = httpClient.fetchRouteCatalog();
        String key = StringUtils.trimToNull(routeKey);
        String state = StringUtils.trimToNull(status);
        List<HeartRouteView> filtered = catalog.getModels().stream()
                .filter(view -> key == null || equalsIgnoreCase(view.getRouteKey(), key))
                .filter(view -> state == null || equalsIgnoreCase(view.getStatus(), state))
                .toList();
        catalog.setModels(new java.util.ArrayList<>(filtered));
        catalog.setCount(filtered.size());
        return catalog;
    }

    private boolean equalsIgnoreCase(String left, String right) {
        return left != null
                && right != null
                && left.trim().toLowerCase(Locale.ROOT).equals(right.trim().toLowerCase(Locale.ROOT));
    }
}
