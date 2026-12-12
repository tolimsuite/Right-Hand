package cn.tolim.righthand.request.dto;

import java.util.List;

public record ShareCreateRequest(Long expiresInSeconds, List<String> fields) {
}
