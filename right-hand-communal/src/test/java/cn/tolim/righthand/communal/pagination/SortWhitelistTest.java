package cn.tolim.righthand.communal.pagination;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SortWhitelistTest {

    private final SortWhitelist whitelist = SortWhitelist.of("created_at", "updated_at");

    @Test
    void acceptsWhitelistedFields() {
        whitelist.validate(List.of(Sort.of("created_at", SortOrder.DESC)));
        whitelist.validate(List.of());
    }

    @Test
    void rejectsUnknownFields() {
        BizException exception = assertThrows(BizException.class,
                () -> whitelist.validate(List.of(Sort.of("secret_column"))));
        assertEquals(CommunalErrorCode.SORT_FIELD_NOT_ALLOWED, exception.errorCode());
    }

    @Test
    void sortFieldMustBeSnakeCaseIdentifier() {
        assertThrows(BizException.class, () -> Sort.of("created; DROP TABLE tasks"));
    }

    @Test
    void rejectsBlankWhitelistEntries() {
        assertThrows(BizException.class, () -> SortWhitelist.of("created_at", " "));
    }
}
