package cn.tolim.righthand.application.core.billing.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class ImagePricingQuotePayload {
    @NotBlank(message = "{validation.application_core.billing.dto.image_pricing_quote_payload.1}")
    private String modelCode;

    @NotBlank(message = "{validation.application_core.billing.dto.image_pricing_quote_payload.2}")
    @Pattern(
            regexp = "(?i)TEXT_TO_IMAGE|IMAGE_TO_IMAGE|IMAGE_EDIT",
            message = "{validation.application_core.billing.dto.image_pricing_quote_payload.3}")
    private String generateMode;

    private String prompt;

    private String size;

    private String resolution;

    private String aspectRatio;

    @Min(value = 1, message = "{validation.application_core.billing.dto.image_pricing_quote_payload.4}")
    @Max(value = 16, message = "{validation.application_core.billing.dto.image_pricing_quote_payload.5}")
    private Integer imageCount;

    @Min(value = 1, message = "{validation.application_core.billing.dto.image_pricing_quote_payload.4}")
    @Max(value = 16, message = "{validation.application_core.billing.dto.image_pricing_quote_payload.5}")
    private Integer expectedImageCount;

    @Min(value = 0, message = "{validation.application_core.billing.dto.image_pricing_quote_payload.6}")
    @Max(value = 100, message = "{validation.application_core.billing.dto.image_pricing_quote_payload.7}")
    private Integer referenceImageCount;
}
