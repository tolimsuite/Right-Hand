package cn.tolim.righthand.communal.web;

import cn.tolim.righthand.communal.error.BizException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MutationIdTest {

    @Test
    void acceptsContractLengthBounds() {
        assertEquals(8, MutationId.of("12345678").value().length());
        assertEquals(128, MutationId.of("a".repeat(128)).value().length());
        assertEquals("abc12345", MutationId.of("abc12345").wire());
    }

    @Test
    void rejectsOutOfBoundsKeys() {
        assertThrows(BizException.class, () -> MutationId.of("short"));
        assertThrows(BizException.class, () -> MutationId.of("a".repeat(129)));
        assertThrows(BizException.class, () -> MutationId.of(null));
    }
}
