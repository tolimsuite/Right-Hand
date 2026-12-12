package cn.tolim.righthand.request.dto;

import java.util.List;

public record NotificationPageView(List<NotificationView> items, long total, int page, int size, boolean hasNext) {
}
