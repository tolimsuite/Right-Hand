package cn.tolim.righthand.request.api;

import java.util.List;

public record VoiceProfilePageView(List<VoiceProfileView> items, long total, int page, int size,
                                   boolean hasNext) {
}
