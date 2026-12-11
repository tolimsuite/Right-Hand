package cn.tolim.righthand.request.api;

import java.util.List;

public record ShareCreateRequest(Long expiresInSeconds, List<String> fields) {
}
