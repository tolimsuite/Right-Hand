package cn.tolim.righthand.application.core.businessscene;

import cn.tolim.righthand.application.core.billing.dto.BillingQuoteRequest;
import cn.tolim.righthand.application.core.billing.service.BillingQuoteService;
import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.compute.ComputeWorkerClient;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class BusinessSceneQuoteService {
    private final BusinessEntrypointService scenes;
    private final BillingQuoteService billing;

    public BusinessSceneQuoteService(BusinessEntrypointService scenes, BillingQuoteService billing) {
        this.scenes = scenes;
        this.billing = billing;
    }

    public record Request(
            String entryKind, String entryCode, String entryVersionId, String modelCode, JsonNode input) {}

    public record Quote(
            String sceneCode,
            String bindingRevision,
            String priceBasisDigest,
            BusinessEntrypointService.Binding entrypoint,
            BillingQuoteVO modelQuote) {}

    public Quote quote(String scene, Request request, Long userId) {
        if (userId == null
                || request == null
                || request.modelCode() == null
                || request.input() == null
                || !request.input().isObject())
            throw new ServiceException(
                    Messages.get("error.application_core.businessscene.business_scene_quote_service.1"), 400);
        var catalog = scenes.read(scene);
        var entry = catalog.bindings().stream()
                .filter(item -> item.available()
                        && item.binding().kind().equals(request.entryKind())
                        && item.binding().code().equals(request.entryCode())
                        && item.binding().versionId().equals(request.entryVersionId()))
                .findFirst()
                .orElseThrow(() -> new ServiceException(
                        Messages.get("error.application_core.businessscene.business_scene_quote_service.2"), 409));
        if (!entry.allowedModelCodes().contains(request.modelCode()))
            throw new ServiceException(
                    Messages.get("error.application_core.businessscene.business_scene_quote_service.3"), 409);
        var model = catalog.models().stream()
                .filter(item -> request.modelCode().equals(item.getModelCode()))
                .findFirst()
                .orElseThrow(() -> new ServiceException(
                        Messages.get("error.application_core.businessscene.business_scene_quote_service.4"), 409));
        if (model.getBilling() == null
                || !Boolean.TRUE.equals(model.getIsFree())
                        && (model.getBilling().getRules() == null
                                || model.getBilling().getRules().isEmpty()))
            throw new ServiceException(
                    Messages.get("error.application_core.businessscene.business_scene_quote_service.5"), 409);
        String type = switch (model.getModelType()) {
            case "text" -> "MEDIA_TEXT";
            case "image" -> "MEDIA_IMAGE";
            case "video" -> "MEDIA_VIDEO";
            default ->
                throw new ServiceException(
                        Messages.get("error.application_core.businessscene.business_scene_quote_service.6"), 400);
        };
        ObjectNode payload = request.input().deepCopy();
        if (payload.hasNonNull("modelName")
                && !request.modelCode().equals(payload.get("modelName").asText()))
            throw new ServiceException(
                    Messages.get("error.application_core.businessscene.business_scene_quote_service.7"), 409);
        payload.put("modelName", request.modelCode());
        if (model.getCapabilityCode() != null) payload.put("capabilityCode", model.getCapabilityCode());
        var input = new BillingQuoteRequest();
        input.setQuoteType(type);
        input.setQuantity(1);
        input.setPayload(payload);
        var quote = billing.quote(input, userId);
        if (!Boolean.TRUE.equals(quote.getMatched()) || !request.modelCode().equals(quote.getModelCode()))
            throw new ServiceException(
                    Messages.get("error.application_core.businessscene.business_scene_quote_service.8"), 409);
        return new Quote(scene, catalog.revision(), ComputeWorkerClient.digest(quote), entry.binding(), quote);
    }
}
