package cn.tolim.righthand.request.api;

import java.util.List;

public record SubjectPageView(List<SubjectView> items, long total, int page, int size, boolean hasNext) {
}
