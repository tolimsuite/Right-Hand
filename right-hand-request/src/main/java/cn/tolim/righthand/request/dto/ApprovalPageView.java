package cn.tolim.righthand.request.dto;

import java.util.List;

public record ApprovalPageView(List<ApprovalView> items, long total, int page, int size, boolean hasNext) {
}
