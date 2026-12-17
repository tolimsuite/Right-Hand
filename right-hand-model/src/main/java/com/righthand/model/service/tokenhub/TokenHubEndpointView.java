package com.righthand.model.service.tokenhub;

public record TokenHubEndpointView(
        String endpointId,
        String endpointName,
        String modelId,
        String modelName,
        String status,
        String modelStatus,
        String serviceType,
        String chargeType,
        Boolean paymentEnabled,
        String modelChargeUnit,
        String stopReason,
        Long rpm,
        Long tpm) {
}
