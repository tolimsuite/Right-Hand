package com.righthand.support.text;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.righthand.support.error.ValidationException;
import org.junit.jupiter.api.Test;

class TextValidatorTest {
    @Test
    void trimsTextAndNormalizesBlankValues() {
        assertThat(TextValidator.trimToNull("  value  ")).isEqualTo("value");
        assertThat(TextValidator.trimToNull(null)).isNull();
        assertThat(TextValidator.trimToNull("   ")).isNull();
    }

    @Test
    void requireTextReturnsTrimmedValueOrThrowsDomainCode() {
        assertThat(TextValidator.requireText("  value  ", "INVALID", "required")).isEqualTo("value");

        ValidationException exception = catchThrowableOfType(
                () -> TextValidator.requireText("  ", "INVALID", "required"),
                ValidationException.class);

        assertThat(exception.code()).isEqualTo("INVALID");
        assertThat(exception.getMessage()).isEqualTo("required");
    }
}
