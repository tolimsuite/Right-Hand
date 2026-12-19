package cn.tolim.righthand.support.enums;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SupportEnumsTest {

    @Test
    void smallFoundationEnumsRemainStable() {
        assertEquals("0", UserStatus.OK.getCode());
        assertEquals("正常", UserStatus.OK.getInfo());
        assertEquals(BusinessStatus.SUCCESS, BusinessStatus.valueOf("SUCCESS"));
        assertEquals(DataSourceType.MASTER, DataSourceType.valueOf("MASTER"));
        assertEquals(LimitType.IP, LimitType.valueOf("IP"));
        assertEquals(OperatorType.MANAGE, OperatorType.valueOf("MANAGE"));
        assertEquals(BusinessType.CLEAN, BusinessType.valueOf("CLEAN"));
        assertEquals(10, BusinessType.values().length);
    }
}
