package cn.tolim.righthand.communal.pagination;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageRequestTest {

    @Test
    void acceptsBoundaries() {
        assertEquals(0, PageRequest.of(0, PageRequest.MAX_SIZE).page());
        assertEquals(PageRequest.MAX_SIZE, PageRequest.of(0, PageRequest.MAX_SIZE).size());
    }

    @Test
    void rejectsNegativePageAndInvalidSize() {
        assertThrows(BizException.class, () -> PageRequest.of(-1, 10));
        assertThrows(BizException.class, () -> PageRequest.of(0, 0));
        BizException tooLarge =
                assertThrows(BizException.class, () -> PageRequest.of(0, PageRequest.MAX_SIZE + 1));
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, tooLarge.errorCode());
    }

    @Test
    void computesOffsetAndDefaultsSorts() {
        PageRequest request = PageRequest.of(2, 20);
        assertEquals(40, request.offset());
        assertTrue(request.sorts().isEmpty());
        assertEquals(List.of(Sort.of("created_at")),
                PageRequest.of(0, 10, List.of(Sort.of("created_at"))).sorts());
    }
}
