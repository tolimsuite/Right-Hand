package cn.tolim.righthand.application.core.tokendance.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;

public interface ITokenDanceCatalogService {
    List<JsonNode> list(String keyword, Long providerId);

    JsonNode detail(String modelId);

    JsonNode preview(Long providerId, String modelId, String protocol);

    List<ImportResult> importModels(Long providerId, String catalogVersion, List<Selection> selections);

    void repairEmptyPricing(Long providerId, String modelId, String protocol, Long configVersion);

    JsonNode status();

    JsonNode refresh();

    record Selection(String modelId, String protocol) {}

    record ImportResult(String modelId, String protocol, Long localModelId, String status) {}
}
