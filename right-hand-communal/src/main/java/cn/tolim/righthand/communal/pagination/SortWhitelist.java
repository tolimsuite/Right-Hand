package cn.tolim.righthand.communal.pagination;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

public final class SortWhitelist {

    private final Set<String> fields;

    private SortWhitelist(Set<String> fields) {
        this.fields = fields;
    }

    public static SortWhitelist of(String... fields) {
        Validate.notNull(fields, "fields");
        for (String field : fields) {
            Validate.notBlank(field, "field");
        }
        return new SortWhitelist(Set.copyOf(Arrays.asList(fields)));
    }

    public void validate(List<Sort> sorts) {
        for (Sort sort : Validate.notNull(sorts, "sorts")) {
            if (!fields.contains(sort.field())) {
                throw new BizException(CommunalErrorCode.SORT_FIELD_NOT_ALLOWED, sort.field());
            }
        }
    }

    public Set<String> fields() {
        return fields;
    }
}
