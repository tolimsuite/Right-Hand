package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.domain.identity.UserSummary;

import java.util.List;

public record UserView(String userId, String name, String email, String status, List<String> roles,
                       String createdAt, String updatedAt) {

    public static UserView of(UserSummary summary) {
        return new UserView(summary.user().userId().value(), summary.user().name(), summary.user().email(),
                summary.user().status().name(), summary.roleCodes().stream().sorted().toList(),
                summary.user().createdAt().toString(), summary.user().updatedAt().toString());
    }
}
