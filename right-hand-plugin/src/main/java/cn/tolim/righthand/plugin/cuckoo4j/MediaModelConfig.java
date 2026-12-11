package cn.tolim.righthand.plugin.cuckoo4j;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record MediaModelConfig(String channelName, String modelId, ChannelCapability capability,
                               String baseUrl, String apiKey, String priceCurrency,
                               Map<String, BigDecimal> priceRates) {

    public MediaModelConfig {
        Validate.notBlank(channelName, "channelName");
        Validate.notBlank(modelId, "modelId");
        Validate.notNull(capability, "capability");
        Validate.isTrue(capability != ChannelCapability.LLM, CommunalErrorCode.INVALID_ARGUMENT, "capability");
        if (priceCurrency != null) {
            Validate.notBlank(priceCurrency, "priceCurrency");
        }
        Map<String, BigDecimal> rates = Validate.notNull(priceRates, "priceRates");
        rates.forEach((unit, rate) -> {
            Validate.notBlank(unit, "priceRates");
            Validate.notNull(rate, "priceRates");
        });
        priceRates = Collections.unmodifiableMap(new LinkedHashMap<>(rates));
    }
}
