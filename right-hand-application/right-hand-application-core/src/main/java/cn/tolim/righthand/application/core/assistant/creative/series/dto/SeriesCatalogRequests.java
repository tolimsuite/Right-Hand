package cn.tolim.righthand.application.core.assistant.creative.series.dto;

import lombok.Data;

public final class SeriesCatalogRequests {
    private SeriesCatalogRequests() {}

    @Data
    public static class Read {
        private Integer afterEpisodeNo;
        private Integer limit;
    }
}
