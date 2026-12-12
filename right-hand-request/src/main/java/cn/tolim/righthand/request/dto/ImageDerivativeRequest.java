package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.domain.media.ImageDerivativeOperation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ImageDerivativeRequest(
        @NotNull @Size(min = 1, max = ImageDerivativeOperation.MAX_OPERATIONS) @Valid
        List<ImageDerivativeOperationRequest> operations) {
}
