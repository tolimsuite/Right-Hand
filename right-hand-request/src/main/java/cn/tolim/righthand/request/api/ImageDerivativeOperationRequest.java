package cn.tolim.righthand.request.api;

import cn.tolim.righthand.domain.media.ImageDerivativeOperation;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = ImageDerivativeOperationRequest.Crop.class, name = "crop"),
        @JsonSubTypes.Type(value = ImageDerivativeOperationRequest.Resize.class, name = "resize"),
        @JsonSubTypes.Type(value = ImageDerivativeOperationRequest.Rotate.class, name = "rotate"),
        @JsonSubTypes.Type(value = ImageDerivativeOperationRequest.Format.class, name = "format"),
        @JsonSubTypes.Type(value = ImageDerivativeOperationRequest.Watermark.class, name = "watermark")
})
public sealed interface ImageDerivativeOperationRequest {

    ImageDerivativeOperation toOperation();

    record Crop(@Min(0) int x,
                @Min(0) int y,
                @Min(1) @Max(ImageDerivativeOperation.MAX_DIMENSION) int width,
                @Min(1) @Max(ImageDerivativeOperation.MAX_DIMENSION) int height)
            implements ImageDerivativeOperationRequest {

        @Override
        public ImageDerivativeOperation toOperation() {
            return new ImageDerivativeOperation.Crop(x, y, width, height);
        }
    }

    record Resize(@Min(1) @Max(ImageDerivativeOperation.MAX_DIMENSION) int width,
                  @Min(1) @Max(ImageDerivativeOperation.MAX_DIMENSION) int height)
            implements ImageDerivativeOperationRequest {

        @Override
        public ImageDerivativeOperation toOperation() {
            return new ImageDerivativeOperation.Resize(width, height);
        }
    }

    record Rotate(@NotNull Integer degrees) implements ImageDerivativeOperationRequest {

        @Override
        public ImageDerivativeOperation toOperation() {
            return new ImageDerivativeOperation.Rotate(degrees);
        }
    }

    record Format(@NotNull ImageFormatRequest format) implements ImageDerivativeOperationRequest {

        @Override
        public ImageDerivativeOperation toOperation() {
            return new ImageDerivativeOperation.Format(format.format());
        }
    }

    record Watermark(@NotBlank @Size(max = ImageDerivativeOperation.Watermark.MAX_TEXT_LENGTH) String text,
                     @NotNull WatermarkPositionRequest position,
                     @NotNull @DecimalMin("0.0") @DecimalMax("1.0") Double opacity,
                     @NotNull @Min(0) @Max(ImageDerivativeOperation.Watermark.MAX_MARGIN) Integer margin)
            implements ImageDerivativeOperationRequest {

        @Override
        public ImageDerivativeOperation toOperation() {
            return new ImageDerivativeOperation.Watermark(text, position.position(), opacity, margin);
        }
    }
}
