package cn.tolim.righthand.request.api;

import java.util.List;

public record CommentPageView(List<CommentView> items, long total, int page, int size, boolean hasNext) {
}
