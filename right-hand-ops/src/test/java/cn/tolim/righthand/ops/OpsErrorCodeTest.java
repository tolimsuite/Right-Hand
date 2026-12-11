package cn.tolim.righthand.ops;

import cn.tolim.righthand.communal.error.ErrorCode;
import cn.tolim.righthand.communal.error.ErrorCodeDomain;
import cn.tolim.righthand.communal.error.ErrorMessageResolver;
import cn.tolim.righthand.communal.error.HttpStatus;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpsErrorCodeTest {

    @Test
    void codesAreValidAndUniqueWithinTheOpsDomain() {
        Set<String> codes = new HashSet<>();
        Set<Integer> numbers = new HashSet<>();
        for (OpsErrorCode errorCode : OpsErrorCode.values()) {
            ErrorCode.validate(errorCode);
            assertTrue(codes.add(errorCode.code()), "duplicate code: " + errorCode.code());
            assertTrue(numbers.add(errorCode.number()), "duplicate number: " + errorCode.number());
            assertTrue(errorCode.code().matches("OPS_\\d{4}"));
            assertEquals(ErrorCodeDomain.OPS, errorCode.domain());
        }
    }

    @Test
    void mapsCodesToHttpStatuses() {
        assertEquals(HttpStatus.NOT_FOUND, OpsErrorCode.WALLET_NOT_FOUND.httpStatus());
        assertEquals(404, OpsErrorCode.WALLET_NOT_FOUND.httpStatus().code());
        assertEquals(HttpStatus.CONFLICT, OpsErrorCode.RESERVATION_EXISTS.httpStatus());
        assertEquals(HttpStatus.CONFLICT, OpsErrorCode.RESERVATION_MISSING.httpStatus());
        assertEquals(HttpStatus.BAD_REQUEST, OpsErrorCode.INVALID_AMOUNT.httpStatus());
        assertEquals(HttpStatus.CONFLICT, OpsErrorCode.INSUFFICIENT_FUNDS.httpStatus());
        assertEquals(HttpStatus.CONFLICT, OpsErrorCode.QUOTA_EXCEEDED.httpStatus());
        assertEquals(409, OpsErrorCode.QUOTA_EXCEEDED.httpStatus().code());
        assertEquals("OPS_6005", OpsErrorCode.QUOTA_EXCEEDED.code());
    }

    @Test
    void messagesResolveFromTheOpsBundlePerLocale() {
        for (Locale locale : List.of(Locale.SIMPLIFIED_CHINESE, Locale.ENGLISH)) {
            ResourceBundle bundle = ResourceBundle.getBundle("i18n.ops.messages", locale);
            for (OpsErrorCode errorCode : OpsErrorCode.values()) {
                assertTrue(bundle.containsKey(errorCode.messageKey()),
                        "missing " + errorCode.messageKey() + " for " + locale);
            }
        }
        assertEquals("钱包不存在：wallet-1",
                ErrorMessageResolver.DEFAULT.resolve(Locale.SIMPLIFIED_CHINESE,
                        OpsErrorCode.WALLET_NOT_FOUND, "wallet-1"));
        assertEquals("Wallet not found: wallet-1",
                ErrorMessageResolver.DEFAULT.resolve(Locale.ENGLISH,
                        OpsErrorCode.WALLET_NOT_FOUND, "wallet-1"));
        assertEquals("Insufficient funds for wallet: wallet-1",
                ErrorMessageResolver.DEFAULT.resolve(Locale.ENGLISH,
                        OpsErrorCode.INSUFFICIENT_FUNDS, "wallet-1"));
        assertEquals("Wallet quota exceeded for the DAILY period: limit 10.00",
                ErrorMessageResolver.DEFAULT.resolve(Locale.ENGLISH,
                        OpsErrorCode.QUOTA_EXCEEDED, "DAILY", "10.00"));
    }
}
