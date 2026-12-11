package cn.tolim.righthand.communal.collection;

import cn.tolim.righthand.communal.validation.Validate;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

public final class CollectionSupport {

    private CollectionSupport() {
    }

    public static <T> List<List<T>> partition(List<T> source, int size) {
        Validate.notNull(source, "source");
        Validate.range(size, "size", 1, Integer.MAX_VALUE);
        List<List<T>> batches = new ArrayList<>();
        for (int index = 0; index < source.size(); index += size) {
            batches.add(List.copyOf(source.subList(index, Math.min(index + size, source.size()))));
        }
        return List.copyOf(batches);
    }

    public static <T> List<T> distinct(List<T> source) {
        return List.copyOf(new LinkedHashSet<>(Validate.notNull(source, "source")));
    }

    public static <T> List<T> orEmpty(List<T> source) {
        return source == null ? List.of() : source;
    }
}
