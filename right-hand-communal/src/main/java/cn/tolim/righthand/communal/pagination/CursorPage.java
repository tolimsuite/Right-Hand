package cn.tolim.righthand.communal.pagination;

import cn.tolim.righthand.communal.validation.Validate;

import java.util.List;

public record CursorPage<T>(List<T> items, String nextCursor) {

    public CursorPage {
        items = List.copyOf(Validate.notNull(items, "items"));
    }

    public static <T> CursorPage<T> of(List<T> items, String nextCursor) {
        return new CursorPage<>(items, nextCursor);
    }

    public boolean hasNext() {
        return nextCursor != null;
    }
}
