package com.righthand.support.pagination;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.righthand.support.error.ValidationException;
import org.junit.jupiter.api.Test;

class PageValidatorTest {
    @Test
    void acceptsBoundaryPages() {
        PageValidator.validate(0, 1);
        PageValidator.validate(100, PageValidator.MAX_PAGE_SIZE);
    }

    @Test
    void rejectsNegativePage() {
        ValidationException exception = catchThrowableOfType(
                () -> PageValidator.validate(-1, 20), ValidationException.class);

        assertThat(exception.code()).isEqualTo("INVALID_PAGE");
        assertThat(exception.getMessage()).isEqualTo("Page must not be negative.");
    }

    @Test
    void rejectsInvalidPageSize() {
        ValidationException tooSmall = catchThrowableOfType(
                () -> PageValidator.validate(0, 0), ValidationException.class);
        ValidationException tooLarge = catchThrowableOfType(
                () -> PageValidator.validate(0, PageValidator.MAX_PAGE_SIZE + 1), ValidationException.class);

        assertThat(tooSmall.code()).isEqualTo("INVALID_PAGE_SIZE");
        assertThat(tooSmall.getMessage()).isEqualTo("Page size must be between 1 and 100.");
        assertThat(tooLarge.code()).isEqualTo("INVALID_PAGE_SIZE");
        assertThat(tooLarge.getMessage()).isEqualTo("Page size must be between 1 and 100.");
    }
}
