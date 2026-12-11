package cn.tolim.righthand.communal.pagination;

import cn.tolim.righthand.communal.validation.Validate;

public record CursorPageRequest(String cursor, int size) {

    public CursorPageRequest {
        Validate.range(size, "size", 1, PageRequest.MAX_SIZE);
    }

    public static CursorPageRequest first() {
        return new CursorPageRequest(null, PageRequest.DEFAULT_SIZE);
    }

    public static CursorPageRequest first(int size) {
        return new CursorPageRequest(null, size);
    }

    public static CursorPageRequest after(String cursor, int size) {
        return new CursorPageRequest(Validate.notBlank(cursor, "cursor"), size);
    }
}
