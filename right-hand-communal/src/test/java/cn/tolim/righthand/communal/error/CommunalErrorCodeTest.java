package cn.tolim.righthand.communal.error;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommunalErrorCodeTest {

    @Test
    void everyCodeIsValidAndUnique() {
        Set<String> codes = new HashSet<>();
        Set<Integer> numbers = new HashSet<>();
        for (CommunalErrorCode errorCode : CommunalErrorCode.values()) {
            ErrorCode.validate(errorCode);
            assertTrue(codes.add(errorCode.code()), "duplicate code: " + errorCode.code());
            assertTrue(numbers.add(errorCode.number()), "duplicate number: " + errorCode.number());
            assertTrue(errorCode.code().matches("COMMUNAL_\\d{4}"));
        }
    }

    @Test
    void mapsCodesToHttpStatuses() {
        assertEquals(HttpStatus.BAD_REQUEST, CommunalErrorCode.INVALID_ARGUMENT.httpStatus());
        assertEquals(400, CommunalErrorCode.INVALID_ARGUMENT.httpStatus().code());
        assertEquals(HttpStatus.UNAUTHORIZED, CommunalErrorCode.UNAUTHENTICATED.httpStatus());
        assertEquals(HttpStatus.CONFLICT, CommunalErrorCode.CONFLICT.httpStatus());
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, CommunalErrorCode.INTERNAL_ERROR.httpStatus());
    }
}
