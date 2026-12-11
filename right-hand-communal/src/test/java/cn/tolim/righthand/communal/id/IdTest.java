package cn.tolim.righthand.communal.id;

import cn.tolim.righthand.communal.error.BizException;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IdTest {

    @Test
    void generatesCanonicalUuidStrings() {
        Id id = Id.generate();
        assertEquals(36, id.value().length());
        assertEquals(id.value().toLowerCase(), id.value());
        assertEquals(id.value(), UUID.fromString(id.value()).toString());
    }

    @Test
    void generatesUniqueIds() {
        Set<String> ids = new HashSet<>();
        for (int index = 0; index < 1000; index++) {
            assertTrue(ids.add(Id.generate().value()));
        }
    }

    @Test
    void normalizesUppercaseInput() {
        Id id = Id.of("550E8400-E29B-41D4-A716-446655440000");
        assertEquals("550e8400-e29b-41d4-a716-446655440000", id.value());
    }

    @Test
    void rejectsMalformedIds() {
        assertThrows(BizException.class, () -> Id.of("not-a-uuid"));
        assertThrows(BizException.class, () -> Id.of("01ARZ3NDEKTSV4RRFFQ69G5FAV"));
        assertThrows(BizException.class, () -> Id.of(null));
    }
}
