package cn.tolim.righthand.communal.collection;

import cn.tolim.righthand.communal.error.BizException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CollectionSupportTest {

    @Test
    void partitionsIntoFixedSizeBatches() {
        List<List<Integer>> batches = CollectionSupport.partition(List.of(1, 2, 3, 4, 5), 2);
        assertEquals(List.of(List.of(1, 2), List.of(3, 4), List.of(5)), batches);
        assertTrue(CollectionSupport.partition(List.of(), 3).isEmpty());
    }

    @Test
    void rejectsNonPositiveBatchSize() {
        assertThrows(BizException.class, () -> CollectionSupport.partition(List.of(1), 0));
    }

    @Test
    void deduplicatesPreservingOrder() {
        assertEquals(List.of("b", "a", "c"), CollectionSupport.distinct(List.of("b", "a", "b", "c")));
    }

    @Test
    void treatsNullAsEmptyOnlyAtBoundaries() {
        assertEquals(List.of(), CollectionSupport.orEmpty(null));
    }
}
