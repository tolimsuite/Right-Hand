package cn.tolim.righthand.communal.validation;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ValidateTest {

    @Test
    void guardsRejectInvalidValuesWithCommunalCode() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> Validate.notBlank(" ", "name")).errorCode());
        assertThrows(BizException.class, () -> Validate.range(5, "size", 1, 4));
        assertThrows(BizException.class, () -> Validate.lengthBetween("ab", "code", 3, 5));
        assertThrows(BizException.class,
                () -> Validate.matches("AB", "code", Pattern.compile("^[a-z]+$")));
    }

    @Test
    void isTrueThrowsGivenErrorCode() {
        BizException exception = assertThrows(BizException.class,
                () -> Validate.isTrue(false, CommunalErrorCode.SORT_FIELD_NOT_ALLOWED, "name"));
        assertEquals("排序字段不允许：name", exception.getMessage());
    }
}
