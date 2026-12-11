package cn.tolim.righthand.domain.media;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

public sealed interface ImageDerivativeOperation {

    int MAX_OPERATIONS = 16;
    int MAX_DIMENSION = 8192;

    record Crop(int x, int y, int width, int height) implements ImageDerivativeOperation {

        public Crop {
            Validate.range(x, "x", 0, Integer.MAX_VALUE);
            Validate.range(y, "y", 0, Integer.MAX_VALUE);
            Validate.range(width, "width", 1, MAX_DIMENSION);
            Validate.range(height, "height", 1, MAX_DIMENSION);
        }
    }

    record Resize(int width, int height) implements ImageDerivativeOperation {

        public Resize {
            Validate.range(width, "width", 1, MAX_DIMENSION);
            Validate.range(height, "height", 1, MAX_DIMENSION);
        }
    }

    record Rotate(int degrees) implements ImageDerivativeOperation {

        public Rotate {
            Validate.isTrue(degrees == 0 || degrees == 90 || degrees == 180 || degrees == 270,
                    CommunalErrorCode.INVALID_ARGUMENT, "degrees");
        }
    }

    record Format(ImageFormat format) implements ImageDerivativeOperation {

        public Format {
            Validate.notNull(format, "format");
        }
    }

    record Watermark(String text, WatermarkPosition position, double opacity, int margin)
            implements ImageDerivativeOperation {

        public static final int MAX_TEXT_LENGTH = 200;
        public static final int MAX_MARGIN = 4096;

        public Watermark {
            Validate.notBlank(text, "text");
            Validate.lengthBetween(text, "text", 1, MAX_TEXT_LENGTH);
            Validate.notNull(position, "position");
            Validate.isTrue(!Double.isNaN(opacity) && opacity >= 0.0 && opacity <= 1.0,
                    CommunalErrorCode.INVALID_ARGUMENT, "opacity");
            Validate.range(margin, "margin", 0, MAX_MARGIN);
        }
    }
}
