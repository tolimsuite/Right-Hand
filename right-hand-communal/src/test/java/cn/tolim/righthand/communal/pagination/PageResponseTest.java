package cn.tolim.righthand.communal.pagination;

import cn.tolim.righthand.communal.error.BizException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageResponseTest {

    @Test
    void computesHasNextFromTotal() {
        List<Integer> items = IntStream.range(0, 20).boxed().toList();
        assertTrue(PageResponse.of(items, 21, PageRequest.of(0, 20)).hasNext());
        assertFalse(PageResponse.of(items, 20, PageRequest.of(0, 20)).hasNext());
        assertFalse(PageResponse.of(items.subList(0, 1), 21, PageRequest.of(1, 20)).hasNext());
    }

    @Test
    void rejectsInvalidTotals() {
        assertThrows(BizException.class, () -> PageResponse.of(List.of(), -1, PageRequest.of(0, 20)));
    }
}
