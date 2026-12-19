package cn.tolim.righthand.communal.validation;

import cn.tolim.righthand.communal.utils.SensitiveWordUtil;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.List;

public class SensitiveWordValidator implements ConstraintValidator<SensitiveWordCheck, String> {

    private String message;
    private String fieldName;

    @Override
    public void initialize(SensitiveWordCheck constraintAnnotation) {
        this.message = constraintAnnotation.message();
        this.fieldName = constraintAnnotation.fieldName();
    }

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isEmpty()) {
            return true;
        }

        List<String> sensitiveWords = SensitiveWordUtil.check(value);
        if (sensitiveWords.isEmpty()) {
            return true;
        }

        context.disableDefaultConstraintViolation();

        String errorMessage;
        if (fieldName != null && !fieldName.isEmpty()) {
            errorMessage =
                    String.format("%s: %s", fieldName, String.format(message, String.join(", ", sensitiveWords)));
        } else {
            errorMessage = String.format("%s (%s)", message, String.join(", ", sensitiveWords));
        }

        context.buildConstraintViolationWithTemplate(errorMessage).addConstraintViolation();

        return false;
    }
}
