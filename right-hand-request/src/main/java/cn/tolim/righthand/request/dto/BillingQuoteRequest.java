package cn.tolim.righthand.request.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record BillingQuoteRequest(@NotBlank @Pattern(regexp = "\\d+(\\.\\d+)?") String estimatedCost,
                                  @NotBlank String currency) {
}
