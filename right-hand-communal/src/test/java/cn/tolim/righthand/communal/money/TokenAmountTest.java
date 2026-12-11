package cn.tolim.righthand.communal.money;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TokenAmountTest {

    @Test
    void addsAndSubtracts() {
        TokenAmount result = TokenAmount.of(1200).minus(TokenAmount.of(200)).plus(TokenAmount.zero());
        assertEquals(1000, result.value());
    }

    @Test
    void rejectsNegativeValues() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> TokenAmount.of(-1)).errorCode());
        assertThrows(BizException.class, () -> TokenAmount.of(1).minus(TokenAmount.of(2)));
    }

    @Test
    void exposesWireValue() {
        assertEquals(42, TokenAmount.of(42).toWire());
        assertEquals(TokenAmount.of(42), TokenAmount.of(42));
    }

    @Test
    void sumsUsageAmounts() {
        assertEquals(TokenAmount.of(300),
                TokenAmount.sum(List.of(TokenAmount.of(100), TokenAmount.of(200))));
        assertEquals(TokenAmount.zero(), TokenAmount.sum(List.of()));
        assertTrue(TokenAmount.zero().isZero());
        assertFalse(TokenAmount.of(1).isZero());
    }
}
