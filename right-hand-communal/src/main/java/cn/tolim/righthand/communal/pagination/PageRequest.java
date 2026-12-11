package cn.tolim.righthand.communal.pagination;

import cn.tolim.righthand.communal.validation.Validate;

import java.util.List;

public record PageRequest(int page, int size, List<Sort> sorts) {

    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 200;

    public PageRequest {
        Validate.range(page, "page", 0, Integer.MAX_VALUE);
        Validate.range(size, "size", 1, MAX_SIZE);
        sorts = sorts == null ? List.of() : List.copyOf(sorts);
    }

    public static PageRequest of(int page, int size) {
        return new PageRequest(page, size, List.of());
    }

    public static PageRequest of(int page, int size, List<Sort> sorts) {
        return new PageRequest(page, size, sorts);
    }

    public static PageRequest firstPage(int size) {
        return of(0, size);
    }

    public long offset() {
        return (long) page * size;
    }
}
