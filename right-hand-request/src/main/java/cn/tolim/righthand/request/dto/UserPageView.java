package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.domain.identity.UserSummary;

import java.util.List;

public record UserPageView(List<UserView> items, long total, int page, int size, boolean hasNext) {

    public static UserPageView of(PageResponse<UserSummary> found) {
        return new UserPageView(found.items().stream().map(UserView::of).toList(), found.total(), found.page(),
                found.size(), found.hasNext());
    }
}
