package cn.tolim.righthand.communal.pagination;

import cn.tolim.righthand.communal.validation.Validate;

import java.util.List;

public record PageResponse<T>(List<T> items, long total, int page, int size, boolean hasNext) {

    public PageResponse {
        items = List.copyOf(Validate.notNull(items, "items"));
        Validate.range(total, "total", 0, Long.MAX_VALUE);
        Validate.range(page, "page", 0, Integer.MAX_VALUE);
        Validate.range(size, "size", 1, PageRequest.MAX_SIZE);
    }

    public static <T> PageResponse<T> of(List<T> items, long total, PageRequest request) {
        Validate.notNull(request, "request");
        boolean hasNext = ((long) request.page() + 1) * request.size() < total;
        return new PageResponse<>(items, total, request.page(), request.size(), hasNext);
    }
}
