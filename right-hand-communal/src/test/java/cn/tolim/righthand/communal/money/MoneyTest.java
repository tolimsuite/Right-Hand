package cn.tolim.righthand.communal.money;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoneyTest {

    private static final String CNY = "CNY";

    @Test
    void normalizesScaleWithHalfUpRounding() {
        assertEquals(new BigDecimal("1.01"), Money.of("1.005", CNY).amount());
        assertEquals(new BigDecimal("-1.01"), Money.of("-1.005", CNY).amount());
        assertEquals(new BigDecimal("0.00"), Money.of("0", CNY).amount());
        assertEquals(new BigDecimal("123456789012345.68"), Money.of("123456789012345.678", CNY).amount());
    }

    @Test
    void addsAndSubtractsSameCurrency() {
        Money result = Money.of("10.50", CNY).plus(Money.of("0.25", CNY)).minus(Money.of("10.75", CNY));
        assertTrue(result.isZero());
    }

    @Test
    void rejectsCurrencyMismatch() {
        BizException exception = assertThrows(BizException.class,
                () -> Money.of("1.00", CNY).plus(Money.of("1.00", "USD")));
        assertEquals(CommunalErrorCode.CURRENCY_MISMATCH, exception.errorCode());
        assertEquals("金额币种不一致：CNY 与 USD", exception.getMessage());
    }

    @Test
    void multipliesAndDividesWithCentralRounding() {
        assertEquals(Money.of("3.33", CNY), Money.of("10.00", CNY).multiply(new BigDecimal("0.333")));
        assertEquals(Money.of("0.01", CNY), Money.of("0.01", CNY).multiply(1L));
        assertEquals(Money.of("3.33", CNY), Money.of("10.00", CNY).divide(new BigDecimal("3")));
        BizException exception = assertThrows(BizException.class,
                () -> Money.of("10.00", CNY).divide(BigDecimal.ZERO));
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
    }

    @Test
    void comparesAcrossScaleAndSign() {
        assertEquals(0, Money.of("1.5", CNY).compareTo(Money.of("1.50", CNY)));
        assertTrue(Money.of("-0.01", CNY).isNegative());
        assertTrue(Money.of("2.00", CNY).compareTo(Money.of("1.99", CNY)) > 0);
    }

    @Test
    void serializesAsStringWithCurrency() {
        Money money = Money.of("12.3", CNY);
        assertEquals("12.30 CNY", money.toWire());
        assertEquals(money, Money.parse("12.30 CNY"));
        assertEquals(money, Money.parse(money.toWire()));
    }

    @Test
    void rejectsMalformedWireFormat() {
        BizException exception = assertThrows(BizException.class, () -> Money.parse("12.30"));
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        assertThrows(BizException.class, () -> Money.parse("12.30 XYZ"));
    }

    @Test
    void supportsZeroFactories() {
        assertTrue(Money.zero(CNY).isZero());
        assertEquals(Currency.getInstance(CNY), Money.zero(CNY).currency());
        assertEquals("0.00 CNY", Money.zero(CNY).toWire());
    }

    @Test
    void sumsLedgerAmountsInOneCurrency() {
        Money total = Money.sum(CNY, List.of(Money.of("1.10", CNY), Money.of("2.05", CNY)));
        assertEquals(Money.of("3.15", CNY), total);
        assertTrue(Money.sum(CNY, List.of()).isZero());
        assertThrows(BizException.class, () -> Money.sum(CNY, List.of(Money.of("1.00", "USD"))));
    }

    @Test
    void classifiesPositiveAmounts() {
        assertTrue(Money.of("0.01", CNY).isPositive());
        assertFalse(Money.zero(CNY).isPositive());
        assertFalse(Money.of("-0.01", CNY).isPositive());
    }
}
