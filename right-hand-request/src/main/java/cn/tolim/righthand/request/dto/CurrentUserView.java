package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.domain.identity.LocalIdentity;

import java.util.List;

public record CurrentUserView(String userId, String name, String subject, String email, String status,
                              List<String> roles, List<String> permissions, List<String> authorities) {

    public static CurrentUserView of(LocalIdentity identity, List<String> authorities) {
        return new CurrentUserView(identity.user().userId().value(), identity.user().name(),
                identity.user().brainIdSubject(), identity.user().email(), identity.user().status().name(),
                identity.roleCodes().stream().sorted().toList(),
                identity.permissionCodes().stream().sorted().toList(), authorities);
    }
}
